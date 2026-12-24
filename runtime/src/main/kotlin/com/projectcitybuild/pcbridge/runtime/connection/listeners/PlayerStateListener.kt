package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionReauthorizer
import com.projectcitybuild.pcbridge.runtime.connection.connectionTracer
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateDestroyedEvent
import com.projectcitybuild.pcbridge.runtime.state.stateTracer
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import kotlin.jvm.java

class PlayerStateListener(
    private val session: SessionStore,
    private val time: LocalizedTime,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val reauthorizer: ConnectionReauthorizer,
    private val errorTracker: ErrorTracker,
    private val lateAuthorizationActions: () -> List<LateAuthorizationAction> = { emptyList() },
) : Listener {
    @EventHandler(
        priority = EventPriority.MONITOR,
        ignoreCancelled = true,
    )
    suspend fun onConnectionPermitted(event: ConnectionPermittedEvent) = event.traced(connectionTracer, this::class.java) {
        log.info { "Creating player state for ${event.playerUUID}" }

        if (event.playerData == null) {
            log.warn { "Player ${event.playerUUID} entered the server but player data unavailable" }
        }
        val playerSession =
            PlayerSession.fromPlayerData(
                event.playerData,
                connectedAt = time.now(),
            )
        session.mutate { state -> state.withNewConnection(event.playerUUID, playerSession) }
        eventBroadcaster.broadcast(
            PlayerStateCreatedEvent(
                state = playerSession,
                playerUUID = event.playerUUID,
            ),
        )
    }

    /**
     * Records that the player joined with their session.
     *
     * The session can be missing after a hot reload. Then the player is
     * authorized again, because without a session the server does not know if the
     * player is banned, and which roles the player has. The other join listeners
     * did not have the session, thus each [LateAuthorizationAction] runs.
     */
    @EventHandler(ignoreCancelled = true)
    suspend fun onPlayerJoin(event: PlayerJoinEvent) = event.traced(stateTracer, this::class.java) {
        val player = event.player
        var authorizedLate = false
        if (player.uniqueId !in session.state.players) {
            log.warn { "Player state was missing on join event" }
            authorizedLate = reauthorizer.authorize(player)
        }
        session.bindEntity(player.uniqueId, player.entityId)
        if (authorizedLate) runLateAuthorizationActions(player)
    }

    private suspend fun runLateAuthorizationActions(player: Player) = lateAuthorizationActions().forEach { action ->
        if (!player.isOnline) return
        try {
            action.onLateAuthorization(player)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            log.error(failure) { "Could not run ${action::class.simpleName} for ${player.uniqueId}" }
            errorTracker.reportSafely(failure)
        }
    }

    /**
     * Destroys PlayerState for the disconnecting user.
     *
     * Note: Runs at highest priority so that it's invoked last
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    suspend fun onPlayerQuit(event: PlayerQuitEvent) = event.traced(stateTracer, this::class.java) {
        val uuid = event.player.uniqueId
        val entityId = event.player.entityId
        log.info { "Destroying player state for $uuid" }

        var removed: PlayerSession? = null
        var wasSuperseded = false
        session.mutate { state ->
            val superseded = state.superseded[uuid]?.takeIf { it.entityId == entityId }
            if (superseded != null) {
                removed = superseded
                wasSuperseded = true
                return@mutate state.copy(superseded = state.superseded - uuid)
            }
            val current = state.players[uuid]
            if (current == null || (current.entityId != null && current.entityId != entityId)) {
                // There is no session, or it belongs to a newer connection.
                return@mutate state
            }
            removed = current
            state.copy(players = state.players - uuid)
        }

        val prevState = removed
        if (prevState == null) {
            log.debug { "Player state did not exist - no clean up needed" }
            return@traced
        }
        if (wasSuperseded) {
            // A newer connection of the player owns the current state, thus
            // the state continues.
            log.info { "Removed the state of a previous connection of $uuid" }
            return@traced
        }
        eventBroadcaster.broadcast(
            PlayerStateDestroyedEvent(
                playerData = prevState,
                playerUUID = uuid,
            ),
        )
    }
}
