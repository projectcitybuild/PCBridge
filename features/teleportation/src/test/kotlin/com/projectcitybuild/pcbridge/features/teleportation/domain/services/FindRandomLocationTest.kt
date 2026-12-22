package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.WorldBorder
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID
import kotlin.random.Random

class FindRandomLocationTest {
    @Test
    fun `uses and validates constrained candidates before returning them`() {
        val world = mock<World>()
        val player = mock<Player>()
        val worldId = UUID.randomUUID()
        whenever(world.uid).thenReturn(worldId)
        whenever(player.location).thenReturn(Location(world, 0.0, 64.0, 0.0))
        val samples = mutableListOf(
            RandomTeleportPosition(2.0, -2.0),
            RandomTeleportPosition(-2.0, -2.0),
            RandomTeleportPosition(-1.0, -2.0),
        )
        val constraint = object : RandomTeleportConstraint {
            override fun sample(random: Random): RandomTeleportPosition = samples.removeAt(0)

            override fun contains(position: RandomTeleportPosition): Boolean = position.x < 0
        }
        val provider = RandomTeleportConstraintProvider { requestedWorldId ->
            assertEquals(worldId, requestedWorldId)
            constraint
        }

        val candidates = FindRandomLocation(provider, Random(42)).candidates(player, attempts = 2)

        assertEquals(2, candidates.size)
        assertEquals(listOf(-1.5, -0.5), candidates.map { it.x })
        assertTrue(candidates.all { it.z == -1.5 && it.y == 0.0 })
    }

    @Test
    fun `bounds retries when no block-centered sample satisfies the constraint`() {
        val world = mock<World>()
        val player = mock<Player>()
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(player.location).thenReturn(Location(world, 0.0, 64.0, 0.0))
        var sampleCount = 0
        val constraint = object : RandomTeleportConstraint {
            override fun sample(random: Random): RandomTeleportPosition {
                sampleCount++
                return RandomTeleportPosition(2.0, 2.0)
            }

            override fun contains(position: RandomTeleportPosition) = false
        }

        val candidates = FindRandomLocation(
            RandomTeleportConstraintProvider { constraint },
            Random(42),
        ).candidates(player, attempts = 2)

        assertTrue(candidates.isEmpty())
        assertTrue(sampleCount in 1..1_000, "The search must stop, but took $sampleCount samples")
    }

    @Test
    fun `every candidate block is inside the native border when no custom constraint exists`() {
        val world = mock<World>()
        val player = mock<Player>()
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(player.location).thenReturn(Location(world, 0.0, 64.0, 0.0))
        val nativeBorder = mock<WorldBorder>()
        whenever(world.worldBorder).thenReturn(nativeBorder)
        whenever(nativeBorder.center).thenReturn(Location(world, -20.0, 0.0, 40.0))
        whenever(nativeBorder.size).thenReturn(8.0)

        val candidates =
            FindRandomLocation(
                constraintProvider = RandomTeleportConstraintProvider { null },
                random = Random(42),
            ).candidates(player, attempts = 200)

        assertEquals(200, candidates.size)
        assertEquals((-24..-17).toSet(), candidates.map { it.blockX }.toSet())
        assertEquals((36..43).toSet(), candidates.map { it.blockZ }.toSet())
    }
}
