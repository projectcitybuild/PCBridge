package com.projectcitybuild.pcbridge.features.spawns.domain.repositories

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.features.spawns.domain.data.SerializableSpawn
import kotlinx.coroutines.test.runTest
import org.bukkit.Location
import org.bukkit.World
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.File
import java.util.UUID

class SpawnRepositoryTest {
    @TempDir
    lateinit var temporaryDirectory: File

    @Test
    fun `a saved spawn keeps its position and rotation after a restart`() = runTest {
        val world = world("world")
        val spawn = Location(world, 10.5, 64.0, -5.25, 90f, 15f)

        repository().set(spawn)

        assertEquals(spawn, repository().get(world))
    }

    @Test
    fun `each world has its own spawn and a world without a saved spawn uses its default`() = runTest {
        val world = world("world")
        val otherWorld = world("other")
        val defaultSpawn = Location(otherWorld, 0.0, 70.0, 0.0)
        whenever(otherWorld.spawnLocation).thenReturn(defaultSpawn)
        val repository = repository()

        repository.set(Location(world, 10.5, 64.0, -5.25))

        assertEquals(defaultSpawn, repository.get(otherWorld))
    }

    @Test
    fun `a saved spawn is available without suspension`() = runTest {
        val world = world("world")
        val spawn = Location(world, 10.5, 64.0, -5.25, 90f, 15f)
        repository().set(spawn)

        assertEquals(spawn, repository().getSync(world))
    }

    @Test
    fun `a change to a returned spawn does not change the saved spawn`() = runTest {
        val world = world("world")
        val spawn = Location(world, 10.5, 64.0, -5.25)
        val repository = repository()
        repository.set(spawn.clone())

        repository.get(world).add(1.0, 1.0, 1.0)

        assertEquals(spawn, repository.getSync(world))
    }

    private fun repository() = SpawnRepository(
        server = mock(),
        fileStorage = JsonFileStorage(object : TypeToken<SerializableSpawn>() {}),
    )

    private fun world(name: String) = mock<World>().also {
        whenever(it.uid).thenReturn(UUID.randomUUID())
        whenever(it.worldFolder).thenReturn(File(temporaryDirectory, name))
    }
}
