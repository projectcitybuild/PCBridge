package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerTeleportEvent

class PlayerMovementListener(
    private val statsCollector: StatsCollector,
) : Listener {
    @EventHandler(ignoreCancelled = true)
    fun onPlayerMove(event: PlayerMoveEvent) {
        if (event is PlayerTeleportEvent) return

        val from = event.from
        val to = event.to
        val fromWorld = from.world ?: return
        val toWorld = to.world ?: return

        if (fromWorld.uid != toWorld.uid) return
        if (from.x == to.x && from.y == to.y && from.z == to.z) return

        statsCollector.blocksTravelled(
            playerUuid = event.player.uniqueId,
            distance = from.distance(to),
        )
    }
}
