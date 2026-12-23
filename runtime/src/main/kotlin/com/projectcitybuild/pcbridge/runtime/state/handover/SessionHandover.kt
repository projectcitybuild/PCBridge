package com.projectcitybuild.pcbridge.runtime.state.handover

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionReauthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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
    private val reauthorizer: ConnectionReauthorizer,
    private val connectionRepository: ConnectionRepository,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val time: LocalizedTime,
    private val errorTracker: ErrorTracker,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val resumeActions: () -> List<OnlinePlayerResumeAction> = { emptyList() },
    private val missedJoinActions: () -> List<MissedJoinAction> = { emptyList() },
    private val launch: (suspend () -> Unit) -> Job,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private var restored = RestoredSessions.NONE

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
     * Puts the sessions of the previous engine in the session store. Call this
     * before the listeners of the engine are active. Then the listeners find the
     * session of a player who joins or leaves while the engine starts.
     *
     * @param serialized The value from [export], or null if there is none.
     */
    suspend fun restore(serialized: String?) {
        restored = parse(serialized)
        val sessions = restored.sessions
        if (sessions.isEmpty()) return
        session.mutate { state -> state.copy(players = state.players + sessions) }
    }

    /**
     * Continues the sessions of the online players. Call this after [restore],
     * when the listeners and integrations of the engine are active.
     *
     * - An online player with a restored session continues that session.
     * - An online player without a restored session is authorized again, as when
     *   the player connects. If the player is not allowed, the player is kicked.
     * - A player who joined with a restored session, and who is not online now,
     *   left during the swap. That session ends.
     * - A player who did not join with their restored session is possibly still
     *   connecting. The session stays, unless it is older than [LOGIN_TIMEOUT].
     * - Then each [OnlinePlayerResumeAction] runs for each player who is still
     *   online.
     * - Each [MissedJoinAction] runs for the players who joined while no engine
     *   was active. This function does not wait for these actions.
     *
     * No engine is active until this function returns. Thus it does not wait
     * until the PCB API ends a session, and waits only [AUTHORIZATION_WAIT] for
     * the authorizations. Then they continue in the background.
     */
    suspend fun resume() {
        val restored = this.restored
        this.restored = RestoredSessions.NONE
        val (onlinePlayers, missedJoins) = withContext(minecraftDispatcher()) {
            val players = server.onlinePlayers.toList()
            players to players.filter { restored.isReadable && !hasJoined(it.uniqueId) }
        }
        if (restored.sessions.isEmpty() && onlinePlayers.isEmpty()) return

        val onlineUuids = onlinePlayers.map { it.uniqueId }.toSet()
        restored.sessions
            .filterKeys { it !in onlineUuids }
            .forEach { (uuid, playerSession) ->
                when {
                    playerSession.entityId != null -> endDepartedSession(uuid, playerSession)
                    playerSession.isLoginPossible() -> announce(uuid)
                    else -> remove(uuid)
                }
            }

        val (continuing, unknown) = onlinePlayers.partition { it.uniqueId in restored.sessions }
        continuing.forEach { player -> runSafely("continue the session", player) { announce(player.uniqueId) } }
        prepare(continuing, missedJoins)

        val authorizations = unknown.map { player ->
            launch {
                // If the result is false, there is nothing to continue: the player
                // is not on the server, or the join listener does this work.
                runSafely("continue the session", player) {
                    if (reauthorizer.authorize(player)) prepare(listOf(player), missedJoins)
                }
            }
        }
        withTimeoutOrNull(AUTHORIZATION_WAIT) { authorizations.joinAll() }
            ?: log.warn { "PCB did not authorize all players in $AUTHORIZATION_WAIT. Continuing in the background." }
    }

    /**
     * Does the work of a join for [players], who have a session now.
     */
    private suspend fun prepare(
        players: List<Player>,
        missedJoins: List<Player>,
    ) {
        bindEntities(players)
        runResumeActions(players)
        runMissedJoinActions(players.filter { it in missedJoins })
    }

    /**
     * Tells if an engine received the join of the player. The listeners of this
     * engine are active, thus this engine possibly received it.
     */
    private fun hasJoined(uuid: UUID) = session.state.players[uuid]?.entityId != null

    private fun PlayerSession.isLoginPossible() = sessionSeconds(time).seconds < LOGIN_TIMEOUT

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
                    runSafely("run ${action::class.simpleName}", player) { action.resume(player) }
                }
            }
        }
    }

    private fun runMissedJoinActions(players: List<Player>) {
        if (players.isEmpty()) return

        // Some actions call the PCB API. Do not delay the start of the engine.
        missedJoinActions().forEach { action ->
            launch {
                withContext(minecraftDispatcher()) {
                    players.filter { it.isOnline }.forEach { player ->
                        runSafely("run ${action::class.simpleName}", player) { action.onMissedJoin(player) }
                    }
                }
            }
        }
    }

    private suspend fun runSafely(
        description: String,
        player: Player,
        work: suspend () -> Unit,
    ) {
        try {
            work()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            log.error(failure) { "Could not $description of ${player.uniqueId}" }
            errorTracker.reportSafely(failure)
        }
    }

    private suspend fun parse(serialized: String?): RestoredSessions {
        if (serialized == null) return RestoredSessions.NONE
        return try {
            val content = json.parseToJsonElement(serialized).jsonObject
            // Another version can have a different format, thus read the version first.
            val document = when (val version = content["version"]?.jsonPrimitive?.intOrNull) {
                SessionHandoverDocument.CURRENT_VERSION -> content
                3 -> upgradeFromVersion3(content)
                2 -> upgradeFromVersion3(upgradeFromVersion2(content))
                else -> {
                    log.warn { "Session handover version $version is not supported. Authorizing online players again." }
                    return RestoredSessions.NONE
                }
            }
            RestoredSessions(
                sessions = json
                    .decodeFromJsonElement(SessionHandoverDocument.serializer(), document)
                    .players
                    .associate { it.toSession() },
                isReadable = true,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            log.error(failure) { "Could not read the session handover. Authorizing online players again." }
            errorTracker.reportSafely(failure)
            RestoredSessions.NONE
        }
    }

    /**
     * Tells the listeners about the session of a player, if the player did not
     * leave in the meantime.
     */
    private suspend fun announce(uuid: UUID) {
        val playerSession = session.state.players[uuid] ?: return
        log.info { "Continuing player state for $uuid" }
        eventBroadcaster.broadcast(
            PlayerStateCreatedEvent(
                state = playerSession,
                playerUUID = uuid,
            ),
        )
    }

    /**
     * @return false if the session was not in the store. Then the player left
     * after the listeners became active, and the listeners ended the session.
     */
    private suspend fun remove(uuid: UUID): Boolean {
        var removed = false
        session.mutate { state ->
            removed = uuid in state.players
            state.copy(players = state.players - uuid)
        }
        return removed
    }

    private suspend fun endDepartedSession(
        uuid: UUID,
        playerSession: PlayerSession,
    ) {
        if (!remove(uuid)) return
        val sessionSeconds = playerSession.sessionSeconds(time)
        launch {
            try {
                val location = withContext(minecraftDispatcher()) { server.getOfflinePlayer(uuid).location }
                if (location == null) {
                    log.warn { "Could not end the session of $uuid: the last location is unknown" }
                    return@launch
                }
                log.info { "Ending the session of $uuid, who left during an engine swap" }
                connectionRepository.end(
                    uuid = uuid,
                    sessionSeconds = sessionSeconds,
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

    /**
     * @param isReadable False if there is no handover that this engine can read.
     * Then the engine does not know which players joined during the swap.
     */
    private class RestoredSessions(
        val sessions: Map<UUID, PlayerSession>,
        val isReadable: Boolean,
    ) {
        companion object {
            val NONE = RestoredSessions(sessions = emptyMap(), isReadable = false)
        }
    }

    private companion object {
        /**
         * The maximum time from the authorization of a connection to the join of
         * the player. The client can download a resource pack in this time.
         */
        val LOGIN_TIMEOUT = 5.minutes

        val AUTHORIZATION_WAIT = 2.seconds
    }
}
