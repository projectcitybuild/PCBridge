package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain

enum class PetPose {
    STANDING,
    SITTING,
    SLEEPING,
    ;

    companion object {
        /** The [frames][com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame] until a pet sits. */
        const val SITS_AFTER = 50L
        const val SLEEPS_AFTER = 300L

        /**
         * @param idleFrames How long the owner has not moved.
         */
        fun after(idleFrames: Long): PetPose = when {
            idleFrames >= SLEEPS_AFTER -> SLEEPING
            idleFrames >= SITS_AFTER -> SITTING
            else -> STANDING
        }
    }
}
