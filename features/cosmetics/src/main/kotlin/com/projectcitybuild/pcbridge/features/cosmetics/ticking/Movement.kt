package com.projectcitybuild.pcbridge.features.cosmetics.ticking

import org.bukkit.entity.Player

enum class Movement {
    /** Does not move. The player can be in the air. */
    IDLE,

    WALKING,

    /** Flies without an elytra. */
    FLYING,

    /** Flies with an elytra. */
    GLIDING,

    /** Moves in a different way, for example in water or in a vehicle. */
    OTHER,
    ;

    companion object {
        fun of(
            player: Player,
            hasMoved: Boolean,
        ): Movement = when {
            player.isGliding -> GLIDING
            player.isInsideVehicle || player.isSwimming -> OTHER
            !hasMoved -> IDLE
            player.isFlying -> FLYING
            else -> WALKING
        }
    }
}
