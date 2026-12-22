package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class CombatStatsListener(
    private val statsCollector: StatsCollector,
) : Listener {
    private val projectileWeapons = ConcurrentHashMap<UUID, String>()

    @EventHandler
    fun onPlayerDeath(event: PlayerDeathEvent) {
        statsCollector.died(event.entity.uniqueId)
        event.entity.killer?.let { killer ->
            statsCollector.playerKilled(killer.uniqueId)
        }

        val source = event.damageSource
        val attacker = sequenceOf(source.directEntity, source.causingEntity)
            .firstNotNullOfOrNull(::playerAttacker)
            ?: return
        if (attacker.uniqueId == event.entity.uniqueId) return

        val weapon = when (val directEntity = source.directEntity) {
            is Projectile -> {
                projectileWeapons[directEntity.uniqueId]
            }
            else -> {
                attacker.inventory.itemInMainHand.type
                    .takeUnless { it == Material.AIR }
                    ?.key
                    ?.toString()
            }
        }

        statsCollector.recordPlayerKill(
            attackerUuid = attacker.uniqueId,
            victimUuid = event.entity.uniqueId,
            weapon = weapon,
        )
    }

    @EventHandler
    fun onProjectileLaunch(event: ProjectileLaunchEvent) {
        val projectile = event.entity
        val shooter = projectile.shooter as? Player ?: return
        val weapon = shooter.inventory.itemInMainHand.type
            .takeUnless { it == Material.AIR }
            ?.key
            ?.toString()
            ?: return

        projectileWeapons[projectile.uniqueId] = weapon
    }

    /**
     * Do not use the hit event for this. The server sends the hit event before
     * the victim dies, and a projectile can hit more than one victim.
     */
    @EventHandler
    fun onProjectileRemoved(event: EntityRemoveFromWorldEvent) {
        projectileWeapons.remove(event.entity.uniqueId)
    }

    @EventHandler
    fun onMobDeath(event: EntityDeathEvent) {
        if (event.entity is Player) return

        event.entity.killer?.let { killer ->
            statsCollector.mobKilled(killer.uniqueId)
        }
    }

    private fun playerAttacker(entity: org.bukkit.entity.Entity?) = when (entity) {
        is Player -> entity
        is Projectile -> entity.shooter as? Player
        else -> null
    }
}
