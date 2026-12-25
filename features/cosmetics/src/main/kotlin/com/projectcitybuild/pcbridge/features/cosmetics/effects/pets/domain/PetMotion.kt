package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Calculates where a pet goes. The pet stays where it is until the player is too
 * far away, thus it does not turn around the player when the player looks around.
 */
object PetMotion {
    class Position(
        val x: Double,
        val y: Double,
        val z: Double,
        val yaw: Float,
    )

    const val FOLLOW_DISTANCE = 2.5
    const val TELEPORT_DISTANCE = 16.0

    /** The part of the distance that the pet moves in one frame. */
    private const val SPEED = 0.3

    /**
     * @param groundY The height for the pet at its new position.
     */
    fun next(
        pet: Position,
        ownerX: Double,
        ownerY: Double,
        ownerZ: Double,
        groundY: (x: Double, z: Double) -> Double,
    ): Position {
        val dx = ownerX - pet.x
        val dz = ownerZ - pet.z
        val distance = hypot(dx, dz)
        // The yaw of a direction (x, z) in Minecraft
        val yaw = if (distance < 0.01) pet.yaw else Math.toDegrees(atan2(-dx, dz)).toFloat()

        if (distance > TELEPORT_DISTANCE || kotlin.math.abs(ownerY - pet.y) > TELEPORT_DISTANCE) {
            return beside(ownerX, ownerZ, yaw, groundY)
        }
        val step = if (distance > FOLLOW_DISTANCE) (distance - FOLLOW_DISTANCE) * SPEED / distance else 0.0
        val x = pet.x + dx * step
        val z = pet.z + dz * step
        return Position(x, groundY(x, z), z, yaw)
    }

    fun beside(
        ownerX: Double,
        ownerZ: Double,
        yaw: Float,
        groundY: (x: Double, z: Double) -> Double,
    ): Position {
        val x = ownerX + 1.0
        val z = ownerZ + 1.0
        return Position(x, groundY(x, z), z, yaw)
    }
}
