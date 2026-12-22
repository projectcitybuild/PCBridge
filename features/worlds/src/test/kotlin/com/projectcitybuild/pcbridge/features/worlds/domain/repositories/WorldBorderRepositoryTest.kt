package com.projectcitybuild.pcbridge.features.worlds.domain.repositories

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.features.worlds.domain.data.SerializableWorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.data.WorldBorder
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.World
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.kotlin.whenever
import java.io.File
import java.util.UUID

class WorldBorderRepositoryTest {
    @TempDir
    lateinit var temporaryDirectory: File

    @Test
    fun `each border shape is the same after a restart`() = runTest {
        listOf(
            WorldBorder.Square(12.5, -8.0, radius = 96.0),
            WorldBorder.Circle(12.5, -8.0, radius = 96.0),
            WorldBorder.Rectangle(12.5, -8.0, width = 160.0, depth = 80.0),
        ).forEach { border ->
            val world = mock(World::class.java)
            whenever(world.uid).thenReturn(UUID.randomUUID())
            whenever(world.worldFolder).thenReturn(File(temporaryDirectory, border.shape.name))

            WorldBorderRepository(mock(Server::class.java), borderFileStorage()).set(world, border)

            assertEquals(
                border,
                WorldBorderRepository(mock(Server::class.java), borderFileStorage()).get(world),
            )
        }
    }

    @Test
    fun `caches malformed border files as absent`() {
        val world = mock(World::class.java)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(world.worldFolder).thenReturn(temporaryDirectory)
        val borderFile = File(temporaryDirectory, "meta/border.json")
        borderFile.parentFile.mkdirs()
        borderFile.writeText("""{"center_x":0.0,"center_z":0.0,"radius":10.0}""")
        val repository =
            WorldBorderRepository(
                mock(Server::class.java),
                borderFileStorage(),
            )

        assertEquals(null, repository.get(world))
        assertEquals(null, repository.get(world))
    }

    @Test
    fun `does not observe external metadata edits until the world cache is evicted`() {
        val world = mock(World::class.java)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(world.worldFolder).thenReturn(temporaryDirectory)
        val borderFile = File(temporaryDirectory, "meta/border.json")
        val repository =
            WorldBorderRepository(
                mock(Server::class.java),
                borderFileStorage(),
            )

        assertEquals(null, repository.get(world))
        borderFile.parentFile.mkdirs()
        borderFile.writeText("""{"center_x":4.0,"center_z":-2.0,"shape":"SQUARE","radius":10.0}""")
        assertEquals(null, repository.get(world))

        repository.unload(world)

        assertEquals(WorldBorder.Square(4.0, -2.0, 10.0), repository.get(world))
    }

    @Test
    fun `caches rectangular border files without both dimensions as absent`() {
        val world = mock(World::class.java)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(world.worldFolder).thenReturn(temporaryDirectory)
        val borderFile = File(temporaryDirectory, "meta/border.json")
        borderFile.parentFile.mkdirs()
        borderFile.writeText("""{"center_x":0.0,"center_z":0.0,"shape":"RECTANGLE","width":16.0}""")
        val repository =
            WorldBorderRepository(
                mock(Server::class.java),
                borderFileStorage(),
            )

        assertEquals(null, repository.get(world))
        assertEquals(null, repository.get(world))
    }

    @Test
    fun `ignores fields that do not belong to the selected border shape`() {
        val world = mock(World::class.java)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(world.worldFolder).thenReturn(temporaryDirectory)
        val borderFile = File(temporaryDirectory, "meta/border.json")
        borderFile.parentFile.mkdirs()
        borderFile.writeText(
            """{"center_x":0.0,"center_z":0.0,"shape":"SQUARE","radius":10.0,"width":16.0,"depth":16.0}""",
        )
        val repository = WorldBorderRepository(mock(Server::class.java), borderFileStorage())

        assertEquals(WorldBorder.Square(0.0, 0.0, 10.0), repository.get(world))
    }

    @Test
    fun `clears the configured border from storage`() = runTest {
        val world = mock(World::class.java)
        val server = mock(Server::class.java)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(world.worldFolder).thenReturn(temporaryDirectory)
        val repository =
            WorldBorderRepository(
                server,
                borderFileStorage(),
            )
        repository.set(
            world,
            WorldBorder.Square(
                centerX = 12.5,
                centerZ = -8.0,
                radius = 96.0,
            ),
        )
        val borderFile = File(temporaryDirectory, "meta/border.json")
        assertTrue(borderFile.exists())

        repository.clear(world)

        assertFalse(borderFile.exists())
        assertEquals(null, repository.get(world))
    }

    private fun borderFileStorage() = JsonFileStorage(object : TypeToken<SerializableWorldBorder>() {})
}
