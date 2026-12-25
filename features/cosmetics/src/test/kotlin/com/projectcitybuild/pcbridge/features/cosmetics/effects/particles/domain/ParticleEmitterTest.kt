package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain

import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class ParticleEmitterTest {
    private val world = mock<World>()
    private val origin = Location(world, 0.0, 64.0, 0.0)
    private val style = ParticleStyle(Particle.FLAME)
    private val received = mutableMapOf<Player, Int>()
    private val emitter = ParticleEmitter { _, _, viewers -> viewers.forEach { received.merge(it, 1, Int::plus) } }

    private fun viewer(
        id: Int,
        location: Location = origin,
    ) = mock<Player>().also {
        whenever(it.entityId).thenReturn(id)
        whenever(it.location).thenReturn(location)
    }

    @Test
    fun `a viewer in a crowd gets a limited number of particles, and fewer when the server is slow`() {
        val viewer = viewer(1)
        val totals = CosmeticLoad.entries.associateWith { load ->
            received.clear()
            emitter.startFrame(load)
            repeat(100) { emitter.emit(style, listOf(origin, origin), listOf(viewer)) }
            received[viewer] ?: 0
        }

        assertEquals(mapOf(CosmeticLoad.FULL to 30, CosmeticLoad.REDUCED to 10, CosmeticLoad.PAUSED to 0), totals)
    }

    @Test
    fun `only players who are near get particles`() {
        val near = viewer(1, Location(world, 32.0, 64.0, 0.0))
        val far = viewer(2, Location(world, 32.1, 64.0, 0.0))
        val differentWorld = mock<World>()
        val otherWorld = viewer(3, Location(differentWorld, 0.0, 64.0, 0.0))

        emitter.startFrame(CosmeticLoad.FULL)
        emitter.emit(style, listOf(origin), listOf(near, far, otherWorld))

        assertEquals(setOf(near), received.keys)
    }
}
