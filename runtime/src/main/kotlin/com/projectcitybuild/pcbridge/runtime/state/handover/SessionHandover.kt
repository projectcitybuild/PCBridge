package com.projectcitybuild.pcbridge.runtime.state.handover

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionAuthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionDecision
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/**
 * Moves player sessions from one engine to the next in a swap.
 *
 * Players stay connected in a swap, thus their sessions continue. The old
 * engine exports the sessions, and the new engine restores them without a call
 * to the PCB API.
 */
class SessionHandover(
    private val session: SessionStore,
    private val server: Server,
    private val authorizer: ConnectionAuthorizer,
    private val connectionRepository: ConnectionRepository,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val time: LocalizedTime,
    private val errorTracker: ErrorTracker,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val resumeActions: () -> List<OnlinePlayerResumeAction> = { emptyList() },
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Exports the sessions that are open now.
     */
    fun export(): String = json.encodeToString(
        SessionHandoverDocument.serializer(),
        SessionHandoverDocument(
            version = SessionHandoverDocument.CURRENT_VERSION,
            players = session.state.players.map { (uuid, playerSession) ->
                PlayerSessionRecord.from(uuid, playerSession)
            },
        ),
    )

    /**
     * Continues the sessions of the online players. Call this after the
     * listeners and integrations of the engine are active.
     *
     * - An online player with an exported session gets that session again.
     * - An online player without an exported session is authorized again, as
     *   when the player connects. If the player is not allowed, the player is
     *   kicked.
     * - A player with an exported session who is not online now left during the
     *   swap. That session ends.
     * - Then each [OnlinePlayerResumeAction] runs for each player who is still
     *   online.
     *
     * @param serialized The value from [export], or null if there is none.
     */
    suspend fun resume(serialized: String?) {
        val restored = parse(serialized)
        val onlinePlayers = withContext(minecraftDispatcher()) { server.onlinePlayers.toList() }
        if (restored.isEmpty() && onlinePlayers.isEmpty()) return

        val onlineUuids = onlinePlayers.map { it.uniqueId }.toSet()
        restored
            .filterKeys { it !in onlineUuids }
            .forEach { (uuid, playerSession) -> endDepartedSession(uuid, playerSession) }

        onlinePlayers.forEach { player ->
            val playerSession = restored[player.uniqueId]
            try {
                if (playerSession != null) {
                    restore(player.uniqueId, playerSession)
                } else {
                    authorizeAgain(player)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                log.error(failure) { "Could not continue the session of ${player.uniqueId}" }
                errorTracker.reportSafely(failure)
            }
        }

        bindEntities(onlinePlayers)
        runResumeActions(onlinePlayers)
    }

    /**
     * Records the entity of each online player in their session, as when the
     * player joins. A session from authorization, or from an engine that did
     * not record the entity, does not have it.
     */
    private suspend fun bindEntities(players: List<Player>) {
        val entities = withContext(minecraftDispatcher()) {
            players.filter { it.isOnline }.associate { it.uniqueId to it.entityId }
        }
        entities.forEach { (uuid, entityId) -> session.bindEntity(uuid, entityId) }
    }

    private suspend fun runResumeActions(players: List<Player>) {
        val actions = resumeActions()
        if (actions.isEmpty()) return

        withContext(minecraftDispatcher()) {
            // A player who was kicked is not online.
            players.filter { it.isOnline }.forEach { player ->
                actions.forEach { action ->
                    try {
                        action.resume(player)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (failure: Exception) {
                        log.error(failure) { "Could not resume ${action::class.simpleName} for ${player.uniqueId}" }
                        errorTracker.reportSafely(failure)
                    }
                }
            }
        }
    }

    private suspend fun parse(serialized: String?): Map<UUID, PlayerSession> {
        if (serialized == null) return emptyMap()
        return try {
            val content = json.parseToJsonElement(serialized).jsonObject
            // Another version can have a different format, thus read the version first.
            val document = when (val version = content["version"]?.jsonPrimitive?.intOrNull) {
                SessionHandoverDocument.CURRENT_VERSION -> content
                3 -> upgradeFromVersion3(content)
                2 -> upgradeFromVersion3(upgradeFromVersion2(content))
                else -> {
                    log.warn { "Session handover version $version is not supported. Authorizing online players again." }
                    return emptyMap()
                }
            }
            json.decodeFromJsonElement(SessionHandoverDocument.serializer(), document).players.associate { it.toSession() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            log.error(failure) { "Could not read the session handover. Authorizing online players again." }
            errorTracker.reportSafely(failure)
            emptyMap()
        }
    }

    private suspend fun restore(
        uuid: UUID,
        playerSession: PlayerSession,
    ) {
        log.info { "Continuing player state for $uuid" }
        session.mutate { state ->
            state.copy(players = state.players + (uuid to playerSession))
        }
        eventBroadcaster.broadcast(
            PlayerStateCreatedEvent(
                state = playerSession,
                playerUUID = uuid,
            ),
        )
    }

    private suspend fun authorizeAgain(player: Player) {
        log.info { "No session to continue for ${player.uniqueId}. Authorizing again." }

        val address = player.address?.address
        val decision = if (address == null) {
            null
        } else {
            try {
                authorizer.authorize(player.uniqueId, address)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                errorTracker.reportSafely(failure)
                null
            }
        }

        when (decision) {
            is ConnectionDecision.Allowed -> eventBroadcaster.broadcast(
                ConnectionPermittedEvent(
                    playerData = decision.playerData,
                    playerUUID = player.uniqueId,
                ),
            )
            // Fail closed, as when the player connects.
            is ConnectionDecision.Denied -> kick(player, decision.reason)
            null -> kick(player, l10n.connection.errorUnableToAuthConnection)
        }
    }

    private suspend fun kick(
        player: Player,
        reason: net.kyori.adventure.text.Component,
    ) = withContext(minecraftDispatcher()) {
        log.info { "Kicking ${player.uniqueId}: the player is not allowed to connect" }
        player.kick(reason)
    }

    private suspend fun endDepartedSession(
        uuid: UUID,
        playerSession: PlayerSession,
    ) {
        try {
            val location = withContext(minecraftDispatcher()) { server.getOfflinePlayer(uuid).location }
            if (location == null) {
                log.warn { "Could not end the session of $uuid: the last location is unknown" }
                return
            }
            log.info { "Ending the session of $uuid, who left during an engine swap" }
            connectionRepository.end(
                uuid = uuid,
                sessionSeconds = playerSession.sessionSeconds(time),
                location = location,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            log.error(failure) { "Could not end the session of $uuid" }
            errorTracker.reportSafely(failure)
        }
    }
}
