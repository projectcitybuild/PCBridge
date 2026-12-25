package com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain

import org.bukkit.entity.Pose

/**
 * The poses that a mannequin permits.
 */
enum class PhotoPose(
    val pose: Pose,
) {
    STANDING(Pose.STANDING),
    SNEAKING(Pose.SNEAKING),
    SLEEPING(Pose.SLEEPING),
    SWIMMING(Pose.SWIMMING),
    GLIDING(Pose.FALL_FLYING),
}
