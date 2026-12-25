package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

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

    class Spot(
        val x: Double,
        val z: Double,
    )

    const val FOLLOW_DISTANCE = 2.5
    const val TELEPORT_DISTANCE = 16.0

    /** The part of the distance that the pet moves in one frame. */
    private const val SPEED = 0.3

    /** The blocks that the pet moves in one frame when it walks around. */
    private const val STROLL_SPEED = 0.12
    private const val MIN_STROLL_DISTANCE = 1.2

    /** Less than [FOLLOW_DISTANCE], thus the pet does not come back immediately. */
    private const val MAX_STROLL_DISTANCE = 2.2
    private const val STROLL_ANGLE = 70.0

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
        val yaw = if (distance < 0.01) pet.yaw else yawOf(dx, dz)

        if (distance > TELEPORT_DISTANCE || kotlin.math.abs(ownerY - pet.y) > TELEPORT_DISTANCE) {
            return beside(ownerX, ownerZ, yaw, groundY)
        }
        val step = if (distance > FOLLOW_DISTANCE) (distance - FOLLOW_DISTANCE) * SPEED / distance else 0.0
        val x = pet.x + dx * step
        val z = pet.z + dz * step
        return Position(x, groundY(x, z), z, yaw)
    }

    /**
     * Moves the pet to [spot] at a constant speed. At the spot, the pet stops.
     */
    fun stroll(
        pet: Position,
        spot: Spot,
        groundY: (x: Double, z: Double) -> Double,
    ): Position {
        val dx = spot.x - pet.x
        val dz = spot.z - pet.z
        val distance = hypot(dx, dz)
        if (distance < 0.01) return Position(pet.x, groundY(pet.x, pet.z), pet.z, pet.yaw)

        val step = minOf(1.0, STROLL_SPEED / distance)
        val x = pet.x + dx * step
        val z = pet.z + dz * step
        return Position(x, groundY(x, z), z, yawOf(dx, dz))
    }

    /**
     * Selects a spot behind the owner. In front of them, the pet would be in the
     * way of a player who builds.
     */
    fun spotBehind(
        ownerX: Double,
        ownerZ: Double,
        ownerYaw: Float,
        random: Random,
    ): Spot {
        val angle = Math.toRadians(ownerYaw + 180.0 + random.nextDouble(-STROLL_ANGLE, STROLL_ANGLE))
        val distance = random.nextDouble(MIN_STROLL_DISTANCE, MAX_STROLL_DISTANCE)
        return Spot(ownerX - sin(angle) * distance, ownerZ + cos(angle) * distance)
    }

    private fun yawOf(
        dx: Double,
        dz: Double,
    ) = Math.toDegrees(atan2(-dx, dz)).toFloat()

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
