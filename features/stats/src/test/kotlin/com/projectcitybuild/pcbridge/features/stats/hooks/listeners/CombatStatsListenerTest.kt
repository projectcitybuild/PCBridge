package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import java.util.UUID

class CombatStatsListenerTest {
    private val statsCollector = mock(StatsCollector::class.java)
    private val listener = CombatStatsListener(statsCollector)

    @Test
    fun `counts player deaths regardless of killer`() {
        val victim = mock(Player::class.java)
        val victimUuid = UUID.randomUUID()
        whenever(victim.uniqueId).thenReturn(victimUuid)
        whenever(victim.killer).thenReturn(null)

        listener.onPlayerDeath(playerDeathEvent(victim))

        verify(statsCollector).died(victimUuid)
        verify(statsCollector, never()).playerKilled(any())
    }

    @Test
    fun `counts a player kill for the killer`() {
        val victim = mock(Player::class.java)
        val killer = mock(Player::class.java)
        whenever(victim.uniqueId).thenReturn(UUID.randomUUID())
        val killerUuid = UUID.randomUUID()
        whenever(victim.killer).thenReturn(killer)
        whenever(killer.uniqueId).thenReturn(killerUuid)

        listener.onPlayerDeath(playerDeathEvent(victim))

        verify(statsCollector).playerKilled(killerUuid)
    }

    @Test
    fun `counts a mob killed by a player`() {
        val mob = mock(LivingEntity::class.java)
        val killer = mock(Player::class.java)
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
        val victim = mock(Player::class.java)
        val killer = mock(Player::class.java)
        whenever(victim.killer).thenReturn(killer)

        listener.onMobDeath(entityDeathEvent(victim))

        verify(statsCollector, never()).mobKilled(any())
    }

    @Test
    fun `does not count a mob killing a player as a player kill`() {
        val victim = mock(Player::class.java)
        whenever(victim.uniqueId).thenReturn(UUID.randomUUID())
        whenever(victim.killer).thenReturn(null)

        listener.onPlayerDeath(playerDeathEvent(victim))

        verify(statsCollector, never()).playerKilled(any())
    }

    private fun playerDeathEvent(player: Player) = mock(PlayerDeathEvent::class.java).also {
        whenever(it.entity).thenReturn(player)
    }

    private fun entityDeathEvent(entity: LivingEntity) = mock(EntityDeathEvent::class.java).also {
        whenever(it.entity).thenReturn(entity)
    }
}
