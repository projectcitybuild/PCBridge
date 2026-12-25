package com.projectcitybuild.pcbridge.platform.paper.teleportation

import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito.never
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class SafeYLocationFinderTest {
    @Test
    fun `does not load an unloaded chunk while searching for a safe y`() {
        val world = mock<World>()
        whenever(world.isChunkLoaded(1, -1)).thenReturn(false)

        val result = SafeYLocationFinder().findY(world, 16, -1)

        assertNull(result)
        verify(world, never()).getBlockAt(any(), any(), any())
    }

    @Test
    fun `lands on the highest safe floor`() {
        assertEquals(8, findY(floors = setOf(3, 7)))
    }

    @Test
    fun `rejects a surface that is not safe and does not land in a cave below it`() {
        assertNull(findY(floors = setOf(3, 7), hazards = setOf(8)))
        assertNull(findY(floors = setOf(3, 7), hazards = setOf(9)))
        assertNull(findY(floors = setOf(3), hazards = setOf(7)))
    }

    @Test
    fun `skips a nether floor without space for the player`() {
        // The player needs two clear blocks above the floor.
        listOf(8, 9).forEach { obstruction ->
            val y = findY(
                floors = setOf(3, 7),
                hazards = setOf(obstruction),
                environment = World.Environment.NETHER,
                maxHeight = 64,
                logicalHeight = 48,
            )
            assertEquals(4, y)
        }
    }

    @Test
    fun `plants and thin snow do not hide the surface`() {
        listOf(Material.AIR, Material.SHORT_GRASS, Material.POPPY, Material.SNOW).forEach { material ->
            assertEquals(LandingType.CLEAR, landingTypeOf(block(material, isPassable = true)), "$material")
        }
        assertEquals(LandingType.FLOOR, landingTypeOf(block(Material.GRASS_BLOCK, isPassable = false)))
    }

    @Test
    fun `passable blocks that are dangerous are hazards`() {
        listOf(Material.WATER, Material.LAVA, Material.FIRE, Material.POWDER_SNOW, Material.END_PORTAL).forEach { material ->
            assertEquals(LandingType.HAZARD, landingTypeOf(block(material, isPassable = true)), "$material")
        }
    }

    @Test
    fun `floors that cause damage are hazards`() {
        listOf(Material.MAGMA_BLOCK, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.CACTUS).forEach { material ->
            assertEquals(LandingType.HAZARD, landingTypeOf(block(material, isPassable = false)), "$material")
        }
    }

    @Test
    fun `can land on the lowest block of the world`() {
        assertEquals(1, findY(floors = setOf(0)))
    }

    @Test
    fun `finds nothing when there is no safe floor`() {
        assertNull(findY(floors = emptySet()))
    }

    @Test
    fun `does not land on the roof of the nether`() {
        assertEquals(41, findY(floors = setOf(40, 127), environment = World.Environment.NETHER, maxHeight = 256, logicalHeight = 128))
    }

    @Test
    fun `moves a player up out of terrain and keeps a height that is clear`() {
        assertEquals(2.25, findYAboveTerrain(y = 2.25, solid = emptySet()))
        assertEquals(6.0, findYAboveTerrain(y = 2.25, solid = setOf(2, 3, 5)), "Block 4 has no space for the head")
        assertEquals(4.0, findYAboveTerrain(y = 2.25, solid = setOf(3)))
        assertEquals(2.25, findYAboveTerrain(y = 2.25, solid = (0..15).toSet()), "There is no clear height")
        assertEquals(200.0, findYAboveTerrain(y = 200.0, solid = setOf(3)))
    }

    private fun findYAboveTerrain(
        y: Double,
        solid: Set<Int>,
    ): Double {
        val world = mock<World>()
        whenever(world.minHeight).thenReturn(0)
        whenever(world.maxHeight).thenReturn(32)
        whenever(world.logicalHeight).thenReturn(16)
        whenever(world.getBlockAt(any(), any(), any())).thenAnswer { invocation ->
            val isPassable = invocation.getArgument<Int>(1) !in solid
            mock<Block>().also { whenever(it.isPassable).thenReturn(isPassable) }
        }
        return SafeYLocationFinder().findYAboveTerrain(world, 0, y, 0)
    }

    private fun findY(
        floors: Set<Int>,
        hazards: Set<Int> = emptySet(),
        environment: World.Environment = World.Environment.NORMAL,
        maxHeight: Int = 16,
        logicalHeight: Int = maxHeight,
    ): Int? {
        val world = mock<World>()
        whenever(world.minHeight).thenReturn(0)
        whenever(world.maxHeight).thenReturn(maxHeight)
        whenever(world.logicalHeight).thenReturn(logicalHeight)
        whenever(world.environment).thenReturn(environment)
        whenever(world.isChunkLoaded(0, 0)).thenReturn(true)
        whenever(world.getBlockAt(any(), any(), any())).thenAnswer { invocation ->
            val y = invocation.getArgument<Int>(1)
            mock<Block>().also { whenever(it.y).thenReturn(y) }
        }
        return SafeYLocationFinder().findY(
            world,
            0,
            0,
            classify = { block ->
                when (block.y) {
                    in floors -> LandingType.FLOOR
                    in hazards -> LandingType.HAZARD
                    else -> LandingType.CLEAR
                }
            },
        )
    }

    private fun block(
        material: Material,
        isPassable: Boolean,
    ) = mock<Block>().also {
        whenever(it.type).thenReturn(material)
        whenever(it.isPassable).thenReturn(isPassable)
    }
}
