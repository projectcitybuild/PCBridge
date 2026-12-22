package com.projectcitybuild.pcbridge.app.engine.assembly

import com.projectcitybuild.pcbridge.features.teleportation.domain.services.FindRandomLocation
import com.projectcitybuild.pcbridge.features.worlds.domain.data.WorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID
import kotlin.math.hypot
import kotlin.random.Random

class WorldBorderRandomTeleportConstraintProviderTest {
    private val worldId = UUID.randomUUID()
    private val world = mock<World>().also { whenever(it.uid).thenReturn(worldId) }
    private val server = mock<Server>().also { whenever(it.getWorld(worldId)).thenReturn(world) }
    private val player = mock<Player>().also {
        whenever(it.location).thenReturn(Location(world, 0.0, 64.0, 0.0))
    }
    private val repository = mock<WorldBorderRepository>()
    private val provider = WorldBorderRandomTeleportConstraintProvider(server, repository)

    private fun candidates(
        border: WorldBorder,
        attempts: Int,
    ): List<Location> {
        whenever(repository.get(world)).thenReturn(border)
        return FindRandomLocation(provider, Random(42)).candidates(player, attempts)
    }

    @Test
    fun `candidates stay inside a rectangular border`() {
        val candidates = candidates(
            WorldBorder.Rectangle(centerX = -20.0, centerZ = 10.0, width = 8.0, depth = 4.0),
            attempts = 10,
        )

        assertEquals(10, candidates.size)
        assertTrue(candidates.all { it.x in -24.0..-16.0 && it.z in 8.0..12.0 })
    }

    @Test
    fun `candidates stay inside a circular border`() {
        val candidates = candidates(
            WorldBorder.Circle(centerX = -20.25, centerZ = 10.75, radius = 8.0),
            attempts = 20,
        )

        assertEquals(20, candidates.size)
        assertTrue(candidates.all { hypot(it.x + 20.25, it.z - 10.75) <= 8.0 })
    }

    @Test
    fun `a small border gives only the block centers that are inside it`() {
        val candidates = candidates(
            WorldBorder.Circle(centerX = 0.0, centerZ = 0.0, radius = 0.75),
            attempts = 5,
        )

        assertEquals(
            setOf(-0.5 to -0.5, -0.5 to 0.5, 0.5 to -0.5, 0.5 to 0.5),
            candidates.map { it.x to it.z }.toSet(),
        )
        assertEquals(4, candidates.size)
    }
}
