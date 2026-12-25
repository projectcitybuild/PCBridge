package com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners

import com.projectcitybuild.pcbridge.features.teleportation.domain.storage.TeleportHistoryStorage
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent

/**
 * Lets a player go back to the location of their death.
 */
class DeathLocationListener(
    private val historyStorage: TeleportHistoryStorage,
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onPlayerDeath(event: PlayerDeathEvent) = event.traced(teleportationTracer, this::class.java) {
        val location = event.player.location
        // A player who goes back to the void dies again
        if (location.y < location.world.minHeight) return@traced

        historyStorage.record(location, event.player)
    }
}
