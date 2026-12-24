package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.platform.paper.listeners.runListenerSafely
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionLifecycleService
import com.projectcitybuild.pcbridge.runtime.connection.connectionTracer
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent

class EndConnectionListener(
    private val connectionLifecycle: ConnectionLifecycleService,
    private val errorTracker: ErrorTracker,
) : Listener {
    @EventHandler(
        priority = EventPriority.HIGHEST,
        ignoreCancelled = true,
    )
    suspend fun onPlayerQuit(event: PlayerQuitEvent) = event.runListenerSafely(
        errorTracker,
        "An error occurred while ending a connection",
    ) {
        event.traced(connectionTracer, this::class.java) {
            connectionLifecycle.endConnection(event.player)
        }
    }
}
