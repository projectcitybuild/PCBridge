package com.projectcitybuild.pcbridge.features.spawns.hooks.listeners

import com.projectcitybuild.pcbridge.features.spawns.domain.repositories.SpawnRepository
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.event.world.WorldLoadEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class SpawnPreloadListenerTest {
    @Test
    fun `loads the spawn of current and new worlds, also after a failure`() {
        val server = mock<Server>()
        val unreadable = mock<World>()
        val world = mock<World>()
        val newWorld = mock<World>()
        val spawnRepository = mock<SpawnRepository>()
        whenever(server.worlds).thenReturn(listOf(unreadable, world))
        whenever(spawnRepository.getSync(unreadable)).thenThrow(IllegalStateException("unreadable"))

        val listener = SpawnPreloadListener(server, spawnRepository)
        listener.onWorldLoad(WorldLoadEvent(newWorld))

        verify(spawnRepository).getSync(world)
        verify(spawnRepository).getSync(newWorld)
    }
}
