package com.projectcitybuild.pcbridge.runtime.teleportation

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
    fun `skips a floor without space for the player`() {
        // The player needs two blocks of air above the floor.
        assertEquals(4, findY(floors = setOf(3, 7), obstructions = setOf(8)))
        assertEquals(4, findY(floors = setOf(3, 7), obstructions = setOf(9)))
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

    private fun findY(
        floors: Set<Int>,
        obstructions: Set<Int> = emptySet(),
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
            isSafeFloor = { it.y in floors },
            isAir = { it.y !in floors && it.y !in obstructions },
        )
    }
}
