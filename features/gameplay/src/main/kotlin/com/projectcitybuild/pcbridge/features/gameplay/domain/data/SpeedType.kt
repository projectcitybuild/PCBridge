package com.projectcitybuild.pcbridge.features.gameplay.domain.data

/**
 * A speed uses the Essentials scale: 1 is the vanilla speed, and [MAX_SPEED] is
 * the fastest that Minecraft allows.
 */
enum class SpeedType(
    private val vanillaSpeed: Float,
) {
    FLY(vanillaSpeed = 0.1f),
    WALK(vanillaSpeed = 0.2f),
    ;

    /**
     * Converts to the value that Bukkit uses. PCB accepts any number, thus a
     * value outside the scale is limited, because Bukkit rejects it.
     */
    fun toBukkit(speed: Double): Float {
        val limited = speed.coerceIn(MIN_SPEED, MAX_SPEED).toFloat()
        if (limited <= 1f) return vanillaSpeed * limited

        val ratio = (limited - 1f) / (MAX_SPEED.toFloat() - 1f)
        return vanillaSpeed + (1f - vanillaSpeed) * ratio
    }

    companion object {
        const val MIN_SPEED = 0.0
        const val MAX_SPEED = 10.0
    }
}
