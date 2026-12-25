package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ArrowShape
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ArrowStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.listeners.ArrowLaunchListener
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.Player
import org.bukkit.entity.Skeleton
import org.bukkit.entity.Trident
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.projectiles.ProjectileSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID
import kotlin.math.hypot

class ArrowTrailsTest {
    private val loadouts = mock<Loadouts>()
    private val audience = mock<CosmeticAudience>()
    private val world = mock<World>()
    private val shooter = mock<Player>()
    private val shown = mutableListOf<Location>()
    private val bursts = mutableListOf<Location>()
    private val particle = ParticleStyle(Particle.FLAME)
    private val impact = ParticleStyle(Particle.HEART)
    private val trails = ArrowTrails(
        loadouts,
        audience,
        ParticleEmitter(ArrowTrails.MAX_PACKETS) { style, location, _ -> (if (style === impact) bursts else shown).add(location) },
    )
    private val listener = ArrowLaunchListener(trails)

    @BeforeEach
    fun setUp() {
        whenever(shooter.uniqueId).thenReturn(UUID.randomUUID())
        whenever(shooter.location).thenReturn(at(0.0))
        wear(ArrowShape.LINE)
        whenever(audience.viewersNear(eq(shooter), any(), any())).thenReturn(listOf(shooter))
    }

    private fun wear(shape: ArrowShape) =
        whenever(loadouts.worn(any(), eq(ParticleSlots.ARROW))).thenReturn(ArrowStyle(particle, shape, impact))

    private fun at(x: Double) = Location(world, x, 64.0, 0.0)

    private fun <T : AbstractArrow> launch(
        arrow: T,
        source: ProjectileSource = shooter,
    ): T {
        whenever(arrow.shooter).thenReturn(source)
        whenever(arrow.isValid).thenReturn(true)
        whenever(arrow.location).thenReturn(at(0.0))
        listener.onLaunch(ProjectileLaunchEvent(arrow))
        return arrow
    }

    private fun moveTo(
        arrow: AbstractArrow,
        x: Double,
        load: CosmeticLoad = CosmeticLoad.FULL,
    ): List<Double> {
        shown.clear()
        whenever(arrow.location).thenReturn(at(x))
        trails.tick(CosmeticFrame(0, load, emptyList()))
        return shown.map { it.x }
    }

    @Test
    fun `the trail of a fast arrow has no gaps, and ends with one burst where the arrow hits a block`() {
        val arrow = launch(mock<Arrow>())

        assertEquals(listOf(0.5, 1.0, 1.5, 2.0), moveTo(arrow, 2.0))
        assertEquals(emptyList<Location>(), bursts)
        whenever(arrow.isInBlock).thenReturn(true)
        assertEquals(listOf(2.5, 3.0), moveTo(arrow, 3.0))
        // For example, a piston moves the block
        assertEquals(emptyList<Double>(), moveTo(arrow, 8.0))
        assertEquals(listOf(at(2.75)), bursts)
    }

    @Test
    fun `an arrow that hits an entity shows a burst, and no trail after that`() {
        val arrow = launch(mock<Arrow>())
        whenever(arrow.isValid).thenReturn(false)

        assertEquals(listOf(0.5, 1.0), moveTo(arrow, 1.0))
        assertEquals(emptyList<Double>(), moveTo(arrow, 4.0))
        assertEquals(listOf(at(0.75)), bursts)
    }

    @Test
    fun `an arrow that a different plugin removes at once shows no burst`() {
        val arrow = launch(mock<Arrow>())
        whenever(arrow.isValid).thenReturn(false)

        moveTo(arrow, 0.0)

        assertEquals(emptyList<Location>(), bursts)
    }

    @Test
    fun `after a pause for lag, the trail continues from the arrow`() {
        val arrow = launch(mock<Arrow>())

        assertEquals(emptyList<Double>(), moveTo(arrow, 4.0, CosmeticLoad.PAUSED))
        assertEquals(listOf(4.5, 5.0), moveTo(arrow, 5.0))
    }

    @Test
    fun `only the arrows of players have a trail`() {
        assertEquals(emptyList<Double>(), moveTo(launch(mock<Arrow>(), source = mock<Skeleton>()), 2.0))
        assertEquals(emptyList<Double>(), moveTo(launch(mock<Trident>()), 2.0))
    }

    @Test
    fun `all three arrows of a crossbow with Multishot have a full trail and a burst`() {
        ArrowShape.entries.forEach { shape ->
            wear(shape)
            val single = launch(mock<Arrow>())
            whenever(single.isInBlock).thenReturn(true)
            val pointsOfOne = moveTo(single, 6.3).size
            bursts.clear()
            val arrows = List(3) { launch(mock<Arrow>()) }
            arrows.forEach {
                whenever(it.isInBlock).thenReturn(true)
                whenever(it.location).thenReturn(at(6.3))
            }

            assertEquals(3 * pointsOfOne, moveTo(arrows.first(), 6.3).size, "$shape")
            assertEquals(3, bursts.size, "$shape")
        }
    }

    @Test
    fun `an arrow that flies straight up has a trail near its path`() {
        ArrowShape.entries.forEach { shape ->
            wear(shape)
            shown.clear()
            val arrow = launch(mock<Arrow>())
            whenever(arrow.location).thenReturn(Location(world, 0.0, 70.0, 0.0))
            whenever(arrow.isInBlock).thenReturn(true)

            trails.tick(CosmeticFrame(0, CosmeticLoad.FULL, emptyList()))

            assertTrue(shown.isNotEmpty(), "$shape")
            // False for a coordinate that is not a number
            assertTrue(shown.all { hypot(it.x, it.z) <= 0.61 && it.y in 64.0..70.0 }, "$shape")
        }
    }
}
