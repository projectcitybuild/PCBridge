package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.PlayerDeathEvent

class CombatStatsListener(
    private val statsCollector: StatsCollector,
) : Listener {
    @EventHandler
    fun onPlayerDeath(event: PlayerDeathEvent) {
        statsCollector.died(event.entity.uniqueId)

        event.entity.killer?.let { killer ->
            statsCollector.playerKilled(killer.uniqueId)
        }
    }

    @EventHandler
    fun onMobDeath(event: EntityDeathEvent) {
        if (event.entity is Player) return

        event.entity.killer?.let { killer ->
            statsCollector.mobKilled(killer.uniqueId)
        }
    }
}
