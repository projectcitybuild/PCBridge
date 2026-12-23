package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

/**
 * Authorizes a player who is on the server but has no session. This occurs in a
 * hot reload, for example when the old engine authorized the connection after it
 * gave its sessions to the new engine.
 */
class ConnectionReauthorizer(
    private val session: SessionStore,
    private val authorizer: ConnectionAuthorizer,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val errorTracker: ErrorTracker,
    private val minecraftDispatcher: () -> CoroutineContext,
) {
    private val inProgress = ConcurrentHashMap.newKeySet<UUID>()

    /**
     * Authorizes [player] as when the player connects. If the player is not
     * allowed, or if the authorization fails, the player is kicked.
     *
     * @return true if this call gave the player a session. False if the player is
     * not on the server now, or if a different call does the authorization.
     */
    suspend fun authorize(player: Player): Boolean {
        val uuid = player.uniqueId
        // The start of an engine and the join of a player can occur together.
        if (!inProgress.add(uuid)) return false
        try {
            if (uuid in session.state.players) return false
            log.info { "No session to continue for $uuid. Authorizing again." }

            when (val decision = decide(player)) {
                is ConnectionDecision.Allowed -> {
                    // If the player left during the authorization, a session
                    // would stay, because no quit event ends it.
                    if (!player.isOnline) return false
                    eventBroadcaster.broadcast(
                        ConnectionPermittedEvent(
                            playerData = decision.playerData,
                            playerUUID = uuid,
                        ),
                    )
                    return true
                }
                // Fail closed, as when the player connects.
                is ConnectionDecision.Denied -> kick(player, decision.reason)
                null -> kick(player, l10n.connection.errorUnableToAuthConnection)
            }
            return false
        } finally {
            inProgress.remove(uuid)
        }
    }

    private suspend fun decide(player: Player): ConnectionDecision? {
        val address = player.address?.address ?: return null
        return try {
            authorizer.authorize(player.uniqueId, address)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            errorTracker.reportSafely(failure)
            null
        }
    }

    private suspend fun kick(
        player: Player,
        reason: Component,
    ) = withContext(minecraftDispatcher()) {
        log.info { "Kicking ${player.uniqueId}: the player is not allowed to connect" }
        player.kick(reason)
    }
}
