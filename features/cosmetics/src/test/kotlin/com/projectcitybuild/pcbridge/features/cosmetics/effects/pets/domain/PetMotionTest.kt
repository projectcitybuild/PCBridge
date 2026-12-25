package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.hypot

class PetMotionTest {
    private fun next(
        pet: PetMotion.Position,
        ownerX: Double,
        ownerY: Double = 64.0,
    ) = PetMotion.next(pet, ownerX, ownerY, ownerZ = 0.0) { _, _ -> ownerY }

    private fun at(x: Double) = PetMotion.Position(x, 64.0, 0.0, yaw = 0f)

    @Test
    fun `a pet near the player does not move`() {
        val position = next(at(0.0), ownerX = PetMotion.FOLLOW_DISTANCE)

        assertEquals(0.0, position.x)
    }

    @Test
    fun `a pet comes to a player who went away, and looks at them`() {
        var pet = at(0.0)
        repeat(50) { pet = next(pet, ownerX = 10.0) }

        assertEquals(10.0 - PetMotion.FOLLOW_DISTANCE, pet.x, 0.1)
        // In Minecraft, the yaw of the direction +x is -90.
        assertEquals(-90f, pet.yaw)
    }

    @Test
    fun `a pet that is too far away appears next to the player`() {
        listOf(next(at(0.0), ownerX = 100.0) to 100.0, next(at(0.0), ownerX = 0.0, ownerY = 200.0) to 0.0).forEach { (pet, ownerX) ->
            assertTrue(hypot(pet.x - ownerX, pet.z) < PetMotion.FOLLOW_DISTANCE)
        }
    }
}
