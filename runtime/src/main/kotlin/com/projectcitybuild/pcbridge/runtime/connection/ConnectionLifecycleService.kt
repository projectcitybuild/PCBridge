package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import org.bukkit.Server
import org.bukkit.entity.Player

class ConnectionLifecycleService(
    private val connectionRepository: ConnectionRepository,
    private val session: SessionStore,
    private val time: LocalizedTime,
    private val server: Server,
) : ShutdownAction {
    suspend fun endConnection(player: Player) {
        val uuid = player.uniqueId
        // Use the session of this connection. A newer connection of the
        // player can own the current session.
        val state =
            session.state.sessionOf(uuid, player.entityId)
                ?: throw Exception("Missing player state for $uuid")

        endConnection(player, state)
    }

    suspend fun endActiveConnections() {
        val playerStates = session.state.players
        val failures = mutableListOf<Exception>()

        server.onlinePlayers.toList().forEach { player ->
            val playerState = playerStates[player.uniqueId] ?: return@forEach

            try {
                endConnection(player, playerState)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                failures.add(failure)
            }
        }

        if (failures.isNotEmpty()) {
            val failure = IllegalStateException(
                "Failed to end ${failures.size} player connections during shutdown",
            )
            failures.forEach(failure::addSuppressed)
            throw failure
        }
    }

    override suspend fun onShutdown(reason: ShutdownReason) {
        // In an engine swap, the players stay connected and the next engine
        // continues their sessions. Thus do not end the sessions.
        if (reason == ShutdownReason.SERVER_STOP) {
            endActiveConnections()
        }
    }

    private suspend fun endConnection(
        player: Player,
        state: PlayerSession,
    ) {
        connectionRepository.end(
            uuid = player.uniqueId,
            sessionSeconds = state.sessionSeconds(time),
            location = player.location,
        )
    }
}
