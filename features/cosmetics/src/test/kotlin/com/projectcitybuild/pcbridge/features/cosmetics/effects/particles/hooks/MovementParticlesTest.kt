package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.AuraShape
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.AuraStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleStyle
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class MovementParticlesTest {
    private val loadouts = mock<Loadouts>()
    private val audience = mock<CosmeticAudience>()
    private val world = mock<World>()
    private val origin = Location(world, 0.0, 64.0, 0.0)
    private val shown = mutableListOf<ParticleStyle>()
    private val particles = MovementParticles(loadouts, ParticleEmitter { style, _, _ -> shown.add(style) })

    private val walking = ParticleStyle(Particle.FLAME)
    private val flying = ParticleStyle(Particle.CLOUD)
    private val gliding = ParticleStyle(Particle.FIREWORK)
    private val aura = ParticleStyle(Particle.WAX_ON)

    private fun player(id: Int) = mock<Player>().also {
        whenever(it.entityId).thenReturn(id)
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.location).thenReturn(origin)
    }

    private fun frame(
        number: Long,
        movement: Movement,
        players: List<Player>,
    ) = CosmeticFrame(number, CosmeticLoad.FULL, players.map { FramePlayer(it, origin, movement, audience) })

    @Test
    fun `each type of movement has its own trail`() {
        val player = player(1)
        whenever(audience.viewersOf(any())).thenReturn(listOf(player))
        whenever(loadouts.worn(any(), eq(ParticleSlots.TRAIL))).thenReturn(walking)
        whenever(loadouts.worn(any(), eq(ParticleSlots.FLIGHT_TRAIL))).thenReturn(flying)
        whenever(loadouts.worn(any(), eq(ParticleSlots.ELYTRA_TRAIL))).thenReturn(gliding)
        whenever(loadouts.worn(any(), eq(ParticleSlots.AURA))).thenReturn(AuraStyle(aura, AuraShape.ORBIT))

        val result = Movement.entries.associateWith { movement ->
            shown.clear()
            particles.tick(frame(0, movement, listOf(player)))
            shown.toList()
        }

        assertEquals(
            mapOf(
                Movement.IDLE to listOf(aura),
                Movement.WALKING to listOf(walking, aura),
                Movement.FLYING to listOf(flying),
                Movement.GLIDING to listOf(gliding),
                Movement.OTHER to emptyList(),
            ),
            result,
        )
    }

    @Test
    fun `wings stay behind a player who turns`() {
        val player = player(1)
        whenever(audience.viewersOf(any())).thenReturn(listOf(player))
        whenever(loadouts.worn(any(), eq(ParticleSlots.AURA))).thenReturn(AuraStyle(aura, AuraShape.WINGS))
        val locations = mutableListOf<Location>()
        val particles = MovementParticles(loadouts, ParticleEmitter { _, location, _ -> locations.add(location) })

        // Looks to negative X
        whenever(player.bodyYaw).thenReturn(90f)
        repeat(20) { particles.tick(frame(it.toLong(), Movement.IDLE, listOf(player))) }

        assertEquals(40, locations.size)
        assertTrue(locations.all { it.x > 0.2 }, "Some points are not behind the player")
        assertEquals(0.0, locations.sumOf { it.z }, 0.001, "One wing is not the same as the other")
    }

    @Test
    fun `in a crowd over the limit, the trail of each player shows at some time`() {
        val viewer = player(1)
        val crowd = (2..80).map(::player)
        whenever(audience.viewersOf(any())).thenReturn(listOf(viewer))
        val styles = crowd.associateWith { ParticleStyle(Particle.FLAME) }
        styles.forEach { (player, style) ->
            val uuid = player.uniqueId
            whenever(loadouts.worn(eq(uuid), eq(ParticleSlots.TRAIL))).thenReturn(style)
        }

        repeat(80) { particles.tick(frame(it.toLong(), Movement.WALKING, crowd)) }

        assertEquals(styles.values.toSet(), shown.toSet())
    }
}
