package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import java.util.UUID

class PlayerMovementListenerTest {
    private val statsCollector = mock(StatsCollector::class.java)
    private val listener = PlayerMovementListener(statsCollector)
    private val world = mock(World::class.java).also {
        whenever(it.uid).thenReturn(UUID.randomUUID())
    }
    private val player = mock(Player::class.java).also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
    }

    @Test
    fun `records actual positional distance`() {
        val event = moveEvent(Location(world, 0.0, 0.0, 0.0), Location(world, 3.0, 4.0, 0.0))

        listener.onPlayerMove(event)

        verify(statsCollector).blocksTravelled(player.uniqueId, 5.0)
    }

    @Test
    fun `ignores rotation-only movement`() {
        val from = Location(world, 1.0, 2.0, 3.0, 10.0f, 20.0f)
        val to = Location(world, 1.0, 2.0, 3.0, 90.0f, 45.0f)

        listener.onPlayerMove(moveEvent(from, to))

        verify(statsCollector, never()).blocksTravelled(eq(player.uniqueId), any())
    }

    @Test
    fun `ignores teleports`() {
        val event = mock(PlayerTeleportEvent::class.java)
        whenever(event.player).thenReturn(player)
        whenever(event.from).thenReturn(Location(world, 0.0, 0.0, 0.0))
        whenever(event.to).thenReturn(Location(world, 10.0, 0.0, 0.0))

        listener.onPlayerMove(event)

        verify(statsCollector, never()).blocksTravelled(eq(player.uniqueId), any())
    }

    @Test
    fun `ignores world changes`() {
        val otherWorld = mock(World::class.java)
        whenever(otherWorld.uid).thenReturn(UUID.randomUUID())

        listener.onPlayerMove(
            moveEvent(
                Location(world, 0.0, 0.0, 0.0),
                Location(otherWorld, 10.0, 0.0, 0.0),
            ),
        )

        verify(statsCollector, never()).blocksTravelled(eq(player.uniqueId), any())
    }

    private fun moveEvent(
        from: Location,
        to: Location,
    ) = mock(PlayerMoveEvent::class.java).also {
        whenever(it.player).thenReturn(player)
        whenever(it.from).thenReturn(from)
        whenever(it.to).thenReturn(to)
    }
}
