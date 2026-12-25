package com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.BackItemStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.WearableSlots
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticFollowers
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Pose
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shows an item on the back of the player.
 *
 * The item is not a passenger of the player, because Paper does not teleport a
 * player who has a passenger.
 */
class BackItemDisplay(
    private val wardrobe: Wardrobe,
    entities: CosmeticEntities,
) : CosmeticTickHandler {
    private val followers = CosmeticFollowers<BackItemStyle, ItemDisplay>(entities, ItemDisplay::class.java) { style, display ->
        display.setItemStack(ItemStack(style.item))
        display.teleportDuration = SMOOTH_TICKS
        display.transformation = Transformation(
            Vector3f(),
            Quaternionf().rotateZ(Math.toRadians(style.tilt.toDouble()).toFloat()),
            Vector3f(style.scale),
            Quaternionf(),
        )
    }

    override fun tick(frame: CosmeticFrame) = followers.update(
        frame = frame,
        styleOf = { wearer ->
            wardrobe.worn(wearer.player.uniqueId, WearableSlots.BACK)?.takeIf { wearer.hasFreeBack() }
        },
        positionOf = { wearer, _ -> wearer.backLocation() },
    )

    private fun FramePlayer.hasFreeBack() = player.pose in UPRIGHT_POSES && player.inventory.chestplate?.type != Material.ELYTRA

    private fun FramePlayer.backLocation(): Location {
        val yaw = Math.toRadians(player.bodyYaw.toDouble())
        val height = if (player.pose == Pose.SNEAKING) SNEAKING_HEIGHT else STANDING_HEIGHT
        return location.clone().apply {
            // The direction of a yaw is (-sin, cos), thus the back is (sin, -cos).
            add(sin(yaw) * DISTANCE, height, -cos(yaw) * DISTANCE)
            this.yaw = player.bodyYaw
            pitch = 0f
        }
    }

    private companion object {
        val UPRIGHT_POSES = setOf(Pose.STANDING, Pose.SNEAKING)
        const val DISTANCE = 0.32
        const val STANDING_HEIGHT = 1.15
        const val SNEAKING_HEIGHT = 0.95
        const val SMOOTH_TICKS = 3
    }
}
