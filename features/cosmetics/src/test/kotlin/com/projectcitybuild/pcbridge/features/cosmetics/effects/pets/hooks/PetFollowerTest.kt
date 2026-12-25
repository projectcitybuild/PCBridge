package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetPose
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetStyle
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import kotlinx.coroutines.Dispatchers
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Bee
import org.bukkit.entity.Cat
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.function.Consumer
import kotlin.random.Random

class PetFollowerTest {
    private val poses = mutableListOf<PetPose>()
    private val cat = PetStyle(Cat::class.java, flies = true, pose = { _, pose -> poses.add(pose) })
    private val bee = PetStyle(Bee::class.java, flies = true)

    private val world = mock<World>()
    private val owner = player(1)
    private val friend = player(2)
    private val stranger = player(3)
    private val loadouts = mock<Loadouts>()
    private val audience = mock<CosmeticAudience>().also {
        whenever(it.viewersOf(owner)).thenReturn(listOf(owner, friend))
    }
    private var affection = 0
    private val pets = PetFollower(
        loadouts = loadouts,
        audience = audience,
        entities = CosmeticEntities(mock(), mock(), { Dispatchers.Unconfined }),
        random = Random(1),
        showAffection = { _, _ -> affection++ },
    )
    private var frame = 0L

    private fun player(id: Int) = mock<Player>().also {
        whenever(it.entityId).thenReturn(id)
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.isOnline).thenReturn(true)
    }

    private inline fun <reified M : Mob> wear(style: PetStyle): M {
        val pet = mock<M>()
        var location = Location(world, 0.0, 0.0, 0.0)
        whenever(pet.entityId).thenReturn(10)
        whenever(pet.world).thenReturn(world)
        whenever(pet.isValid).thenReturn(true)
        whenever(pet.scoreboardTags).thenReturn(setOf("pcbridge_cosmetic"))
        whenever(pet.location).thenAnswer { location.clone() }
        whenever(pet.teleport(any<Location>())).thenAnswer { call ->
            location = call.getArgument(0)
            true
        }
        whenever(world.spawn(any(), eq(M::class.java), any<Consumer<M>>())).thenAnswer { call ->
            location = call.getArgument(0)
            pet
        }
        whenever(loadouts.worn(owner.uniqueId, PetSlots.PET)).thenReturn(style)
        tick()
        return pet
    }

    private fun tick(
        movement: Movement = Movement.IDLE,
        times: Long = 1,
        afterEach: () -> Unit = {},
    ) = repeat(times.toInt()) {
        val location = Location(world, 0.0, 64.0, 0.0, 0f, 0f)
        pets.tick(CosmeticFrame(frame++, CosmeticLoad.FULL, listOf(FramePlayer(owner, location, movement, audience))))
        afterEach()
    }

    @Test
    fun `a pet sits, then sleeps, while its owner rests, and stands when they move`() {
        wear<Cat>(cat)

        tick(times = PetPose.SITS_AFTER - 1)
        assertEquals(emptyList<PetPose>(), poses)
        tick()
        assertEquals(listOf(PetPose.SITTING), poses)
        tick(times = PetPose.SLEEPS_AFTER - PetPose.SITS_AFTER)
        tick(Movement.WALKING)

        assertEquals(listOf(PetPose.SITTING, PetPose.SLEEPING, PetPose.STANDING), poses)
    }

    @Test
    fun `a pet that cannot sit walks around, but not in front of its owner`() {
        val pet = wear<Bee>(bee)
        val visited = mutableSetOf<Pair<Double, Double>>()

        // The owner looks to +z. A new pet starts in front of them.
        tick(times = PetPose.SITS_AFTER + 60)
        tick(times = 500) {
            val at = pet.location
            visited.add(at.x to at.z)
            assertTrue(at.z < 0.0) { "The pet is at ${at.x}, ${at.z}" }
        }

        assertTrue(visited.size > 20)
    }

    @Test
    fun `players who see a pet can stroke it, but not without a pause`() {
        val pet = wear<Cat>(cat)
        tick()

        pets.stroke(stranger, pet)
        assertEquals(0, affection)
        pets.stroke(friend, pet)
        pets.stroke(owner, pet)
        assertEquals(1, affection)

        tick(times = 9)
        pets.stroke(owner, pet)
        assertEquals(1, affection)
        tick()
        pets.stroke(owner, pet)
        assertEquals(2, affection)
    }

    @Test
    fun `a pet that sleeps sits up when a player strokes it`() {
        val pet = wear<Cat>(cat)
        tick(times = PetPose.SLEEPS_AFTER)

        pets.stroke(friend, pet)
        tick()

        assertEquals(listOf(PetPose.SITTING, PetPose.SLEEPING, PetPose.SITTING), poses)
    }
}
