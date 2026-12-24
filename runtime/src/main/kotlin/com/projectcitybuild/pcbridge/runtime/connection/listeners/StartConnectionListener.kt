package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.platform.paper.listeners.runListenerSafely
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.connectionTracer
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Tells PCB that the player is online on this server, so that PCB opens their session.
 * If this fails, the next report of the online players opens the session.
 */
class StartConnectionListener(
    private val connectionRepository: ConnectionRepository,
    private val errorTracker: ErrorTracker,
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    suspend fun onPlayerJoin(event: PlayerJoinEvent) = event.runListenerSafely(
        errorTracker,
        "An error occurred while starting a connection",
    ) {
        event.traced(connectionTracer, this::class.java) {
            connectionRepository.start(event.player.uniqueId)
        }
    }
}
