package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.ArrowTrails
import com.projectcitybuild.pcbridge.platform.paper.listeners.tracedSync
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Player
import org.bukkit.entity.Trident
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.ProjectileLaunchEvent

/**
 * Finds the arrows that players shoot from bows and crossbows.
 */
class ArrowLaunchListener(
    private val arrowTrails: ArrowTrails,
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onLaunch(event: ProjectileLaunchEvent) {
        // Skeletons and dispensers shoot frequently, thus trace only the arrows of players
        val arrow = event.entity as? AbstractArrow ?: return
        val shooter = arrow.shooter as? Player ?: return
        if (arrow is Trident) return

        event.tracedSync(cosmeticsTracer, this::class.java) { arrowTrails.onLaunched(arrow, shooter) }
    }
}
