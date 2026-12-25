package com.projectcitybuild.pcbridge.features.cosmetics.ticking

/**
 * How much work the cosmetics can do. Cosmetics are less important than the
 * game, thus they do less when the server is slow.
 */
enum class CosmeticLoad {
    FULL,
    REDUCED,
    PAUSED,
    ;

    companion object {
        /** A tick must complete in 50 ms. */
        private const val REDUCED_FROM_MS = 40.0
        private const val PAUSED_FROM_MS = 47.0

        fun of(averageTickMs: Double): CosmeticLoad = when {
            averageTickMs >= PAUSED_FROM_MS -> PAUSED
            averageTickMs >= REDUCED_FROM_MS -> REDUCED
            else -> FULL
        }
    }
}
