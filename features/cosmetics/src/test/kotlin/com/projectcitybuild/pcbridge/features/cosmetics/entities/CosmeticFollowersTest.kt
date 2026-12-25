package com.projectcitybuild.pcbridge.features.cosmetics.entities

import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import kotlinx.coroutines.Dispatchers
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Cat
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.function.Consumer

class CosmeticFollowersTest {
    private val spawned = mutableListOf<Cat>()
    private var canSpawn = true
    private val world = world()
    private val otherWorld = world()
    private val owner = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.isOnline).thenReturn(true)
        whenever(it.gameMode).thenReturn(GameMode.CREATIVE)
        whenever(it.trackedBy).thenReturn(emptySet())
    }
    private val entities = CosmeticEntities(mock(), mock(), { Dispatchers.Unconfined })
    private val followers = CosmeticFollowers<String, Cat>(entities, typeOf = { Cat::class.java }) { _, _ -> }
    private val audience = CosmeticAudience(mock<CosmeticSettings>())
    private var style: String? = "tabby"

    private fun world() = mock<World>().also { world ->
        whenever(world.spawn(any(), eq(Cat::class.java), any<Consumer<Cat>>())).thenAnswer { call ->
            val cat = mock<Cat>()
            whenever(cat.world).thenReturn(world)
            whenever(cat.location).thenReturn(call.getArgument<Location>(0))
            whenever(cat.isValid).thenReturn(canSpawn)
            call.getArgument<Consumer<Cat>>(2).accept(cat)
            spawned.add(cat)
            cat
        }
    }

    private fun tick(
        location: Location = Location(world, 0.0, 64.0, 0.0),
        isOnline: Boolean = true,
    ) {
        val player = FramePlayer(owner, location, Movement.IDLE, audience)
        val frame = CosmeticFrame(0, CosmeticLoad.FULL, listOf(player).filter { isOnline })
        followers.update(frame, styleOf = { style }, positionOf = { wearer, _ -> wearer.location })
    }

    @Test
    fun `one entity follows the player, and only the viewers see it`() {
        tick()
        tick(Location(world, 5.0, 64.0, 0.0))

        val cat = spawned.single()
        verify(cat).teleport(Location(world, 5.0, 64.0, 0.0))
        verify(cat).isVisibleByDefault = false
        verify(cat).isPersistent = false
        verify(owner).showEntity(any(), eq(cat))
        verify(cat, never()).remove()
    }

    @Test
    fun `the entity goes away when the player removes the cosmetic, hides, or leaves`() {
        val changes = listOf<() -> Unit>(
            { style = null },
            { whenever(owner.isInvisible).thenReturn(true) },
            { },
        )
        changes.forEachIndexed { index, change ->
            style = "tabby"
            whenever(owner.isInvisible).thenReturn(false)
            tick()
            change()
            tick(isOnline = index != changes.lastIndex)

            verify(spawned.last()).remove()
        }
        assertEquals(changes.size, spawned.size)
    }

    @Test
    fun `a new entity replaces one in a different world, or one that the server removed`() {
        tick()
        tick(Location(otherWorld, 0.0, 64.0, 0.0))
        verify(spawned[0]).remove()
        assertEquals(otherWorld, spawned[1].world)

        whenever(spawned[1].isValid).thenReturn(false)
        tick(Location(otherWorld, 0.0, 64.0, 0.0))
        assertEquals(3, spawned.size)
    }

    @Test
    fun `a plugin that refuses the entity does not cause a failure`() {
        canSpawn = false

        tick()

        verify(owner, never()).showEntity(any(), any())
    }
}
