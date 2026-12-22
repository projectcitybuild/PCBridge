package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.Material
import org.bukkit.damage.DamageSource
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.projectiles.ProjectileSource
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.withSettings
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import java.util.UUID

class CombatStatsListenerTest {
    private val statsCollector = mock(StatsCollector::class.java)
    private val listener = CombatStatsListener(statsCollector)

    @Test
    fun `records a direct player kill and its melee weapon`() {
        val victim = player()
        val attacker = player()
        val attackerUuid = UUID.randomUUID()
        val victimUuid = UUID.randomUUID()
        whenever(attacker.uniqueId).thenReturn(attackerUuid)
        whenever(victim.uniqueId).thenReturn(victimUuid)
        whenever(victim.killer).thenReturn(attacker)
        val attackerInventory = inventory(Material.DIAMOND_SWORD)
        whenever(attacker.inventory).thenReturn(attackerInventory)

        listener.onPlayerDeath(playerDeathEvent(victim, damageSource(attacker, attacker)))

        verify(statsCollector).died(victimUuid)
        verify(statsCollector).playerKilled(attackerUuid)
        verify(statsCollector).recordPlayerKill(
            eq(attackerUuid),
            eq(victimUuid),
            eq("minecraft:diamond_sword"),
            any(),
        )
    }

    @Test
    fun `records a projectile kill using the weapon captured at launch`() {
        val victim = player()
        val attacker = mock(
            Player::class.java,
            withSettings().extraInterfaces(ProjectileSource::class.java),
        )
        val projectile = mock(Projectile::class.java)
        val attackerUuid = UUID.randomUUID()
        val victimUuid = UUID.randomUUID()
        val projectileUuid = UUID.randomUUID()
        whenever(attacker.uniqueId).thenReturn(attackerUuid)
        whenever(victim.uniqueId).thenReturn(victimUuid)
        whenever(victim.killer).thenReturn(attacker)
        val attackerInventory = inventory(Material.BOW)
        whenever(attacker.inventory).thenReturn(attackerInventory)
        whenever(projectile.uniqueId).thenReturn(projectileUuid)
        whenever(projectile.shooter).thenReturn(attacker as ProjectileSource)

        val launchEvent = mock(ProjectileLaunchEvent::class.java)
        whenever(launchEvent.entity).thenReturn(projectile)
        listener.onProjectileLaunch(launchEvent)

        listener.onPlayerDeath(playerDeathEvent(victim, damageSource(projectile, projectile)))

        verify(statsCollector).recordPlayerKill(
            eq(attackerUuid),
            eq(victimUuid),
            eq("minecraft:bow"),
            any(),
        )
    }

    @Test
    fun `a projectile keeps its weapon when it hits the victim before the death`() {
        val victim = player()
        val attacker = mock(
            Player::class.java,
            withSettings().extraInterfaces(ProjectileSource::class.java),
        )
        val arrow = mock(Projectile::class.java)
        whenever(attacker.uniqueId).thenReturn(UUID.randomUUID())
        whenever(victim.uniqueId).thenReturn(UUID.randomUUID())
        val attackerInventory = inventory(Material.BOW)
        whenever(attacker.inventory).thenReturn(attackerInventory)
        whenever(arrow.uniqueId).thenReturn(UUID.randomUUID())
        whenever(arrow.shooter).thenReturn(attacker as ProjectileSource)
        val launch = mock(ProjectileLaunchEvent::class.java)
        whenever(launch.entity).thenReturn(arrow)
        val hit = mock(ProjectileHitEvent::class.java)
        whenever(hit.entity).thenReturn(arrow)

        // The server sends the hit event before it damages the victim
        dispatch(launch)
        dispatch(hit)
        dispatch(playerDeathEvent(victim, damageSource(arrow, attacker)))

        verify(statsCollector).recordPlayerKill(any(), any(), eq("minecraft:bow"), any())
    }

    @Test
    fun `forgets the weapon when the projectile leaves the world`() {
        val victim = player()
        val attacker = mock(
            Player::class.java,
            withSettings().extraInterfaces(ProjectileSource::class.java),
        )
        val arrow = mock(Projectile::class.java)
        whenever(attacker.uniqueId).thenReturn(UUID.randomUUID())
        whenever(victim.uniqueId).thenReturn(UUID.randomUUID())
        val attackerInventory = inventory(Material.BOW)
        whenever(attacker.inventory).thenReturn(attackerInventory)
        whenever(arrow.uniqueId).thenReturn(UUID.randomUUID())
        whenever(arrow.shooter).thenReturn(attacker as ProjectileSource)
        val launch = mock(ProjectileLaunchEvent::class.java)
        whenever(launch.entity).thenReturn(arrow)
        val removal = mock(EntityRemoveFromWorldEvent::class.java)
        whenever(removal.entity).thenReturn(arrow)

        dispatch(launch)
        dispatch(removal)
        dispatch(playerDeathEvent(victim, damageSource(arrow, attacker)))

        verify(statsCollector).recordPlayerKill(any(), any(), eq(null), any())
    }

    @Test
    fun `does not attribute an environmental death to a player`() {
        val victim = player()
        val victimUuid = UUID.randomUUID()
        whenever(victim.uniqueId).thenReturn(victimUuid)

        listener.onPlayerDeath(playerDeathEvent(victim, damageSource(null, null)))

        verify(statsCollector).died(victimUuid)
        verify(statsCollector, never()).playerKilled(any())
        verify(statsCollector, never()).recordPlayerKill(any(), any(), any(), any())
    }

    @Test
    fun `counts a mob killed by a player`() {
        val mob = mock(LivingEntity::class.java)
        val killer = player()
        val killerUuid = UUID.randomUUID()
        whenever(mob.killer).thenReturn(killer)
        whenever(killer.uniqueId).thenReturn(killerUuid)

        listener.onMobDeath(entityDeathEvent(mob))

        verify(statsCollector).mobKilled(killerUuid)
    }

    @Test
    fun `does not count a mob killed by another mob`() {
        val mob = mock(LivingEntity::class.java)
        whenever(mob.killer).thenReturn(null)

        listener.onMobDeath(entityDeathEvent(mob))

        verify(statsCollector, never()).mobKilled(any())
    }

    @Test
    fun `does not count a player death as a mob kill`() {
        val victim = player()
        val killer = player()
        whenever(victim.killer).thenReturn(killer)

        listener.onMobDeath(entityDeathEvent(victim))

        verify(statsCollector, never()).mobKilled(any())
    }

    /**
     * Calls each handler that the server calls for [event].
     */
    private fun dispatch(event: Event) = CombatStatsListener::class.java.declaredMethods
        .filter { it.isAnnotationPresent(EventHandler::class.java) && it.parameterTypes.single().isInstance(event) }
        .forEach { it.invoke(listener, event) }

    private fun player() = mock(Player::class.java)

    private fun inventory(material: Material): PlayerInventory {
        val inventory = mock(PlayerInventory::class.java)
        val itemStack = mock(ItemStack::class.java)
        whenever(itemStack.type).thenReturn(material)
        whenever(inventory.itemInMainHand).thenReturn(itemStack)
        return inventory
    }

    private fun playerDeathEvent(
        player: Player,
        source: DamageSource,
    ) = mock(PlayerDeathEvent::class.java).also {
        whenever(it.entity).thenReturn(player)
        whenever(it.damageSource).thenReturn(source)
    }

    private fun damageSource(
        direct: org.bukkit.entity.Entity?,
        causing: org.bukkit.entity.Entity?,
    ) = mock(DamageSource::class.java).also {
        whenever(it.directEntity).thenReturn(direct)
        whenever(it.causingEntity).thenReturn(causing)
    }

    private fun entityDeathEvent(entity: LivingEntity) = mock(EntityDeathEvent::class.java).also {
        whenever(it.entity).thenReturn(entity)
    }
}
