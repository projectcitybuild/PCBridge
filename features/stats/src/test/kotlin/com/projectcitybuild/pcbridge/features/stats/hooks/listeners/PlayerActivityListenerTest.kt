package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.GameMode
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class PlayerActivityListenerTest {
    private val statsCollector = mock(StatsCollector::class.java)
    private val listener = PlayerActivityListener(statsCollector)

    @Test
    fun `join starts tracking in the current world and game mode`() {
        val player = player()
        val event = mock(PlayerJoinEvent::class.java)
        whenever(event.player).thenReturn(player)

        listener.onPlayerJoin(event)

        verify(statsCollector).updateWorldTime(player.uniqueId, player.world.uid, player.gameMode)
    }

    @Test
    fun `world change updates the tracked world`() {
        val player = player()
        val event = mock(PlayerChangedWorldEvent::class.java)
        whenever(event.player).thenReturn(player)

        listener.onWorldChange(event)

        verify(statsCollector).updateWorldTime(player.uniqueId, player.world.uid, player.gameMode)
    }

    @Test
    fun `game mode change uses the incoming mode`() {
        val player = player()
        val event = mock(PlayerGameModeChangeEvent::class.java)
        whenever(event.player).thenReturn(player)
        whenever(event.newGameMode).thenReturn(GameMode.SPECTATOR)

        listener.onGameModeChange(event)

        verify(statsCollector).updateWorldTime(player.uniqueId, player.world.uid, GameMode.SPECTATOR)
    }

    @Test
    fun `quit finalizes the current interval`() {
        val player = player()
        val event = mock(PlayerQuitEvent::class.java)
        whenever(event.player).thenReturn(player)

        listener.onPlayerQuit(event)

        verify(statsCollector).stopWorldTime(player.uniqueId)
    }

    private fun player(): Player {
        val player = mock(Player::class.java)
        val world = mock(World::class.java)
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(player.world).thenReturn(world)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(player.gameMode).thenReturn(GameMode.SURVIVAL)
        return player
    }
}
