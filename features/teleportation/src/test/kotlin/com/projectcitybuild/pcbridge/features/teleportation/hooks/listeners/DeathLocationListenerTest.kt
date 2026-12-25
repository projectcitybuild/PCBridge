package com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners

import com.projectcitybuild.pcbridge.features.teleportation.domain.storage.TeleportHistoryStorage
import kotlinx.coroutines.test.runTest
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.entity.PlayerDeathEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class DeathLocationListenerTest {
    private val historyStorage = mock<TeleportHistoryStorage>()
    private val listener = DeathLocationListener(historyStorage)
    private val world = mock<World>().also {
        whenever(it.minHeight).thenReturn(-64)
    }
    private val player = mock<Player>()
    private val event = mock<PlayerDeathEvent>().also {
        whenever(it.player).thenReturn(player)
    }

    @Test
    fun `saves the location of a death`() = runTest {
        val location = Location(world, 1.0, 64.0, 2.0)
        whenever(player.location).thenReturn(location)

        listener.onPlayerDeath(event)

        verify(historyStorage).record(location, player)
    }

    @Test
    fun `does not save a death in the void`() = runTest {
        whenever(player.location).thenReturn(Location(world, 1.0, -70.0, 2.0))

        listener.onPlayerDeath(event)

        verify(historyStorage, never()).record(any(), any())
    }
}
