package com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain

import com.destroystokyo.paper.ClientOption
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntity
import com.projectcitybuild.pcbridge.features.cosmetics.sessions.TimedSessions
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import io.papermc.paper.datacomponent.item.ResolvableProfile
import org.bukkit.Location
import org.bukkit.entity.Mannequin
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import java.time.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * Puts a mannequin of a player in the world, thus the player can take a photo of
 * themselves in their build. Each player has a maximum of one mannequin, which
 * stays for a short time.
 */
class PhotoPoses(
    private val entities: CosmeticEntities,
    private val audience: CosmeticAudience,
    private val configure: (Mannequin, Player, PhotoPose) -> Unit = ::copyPlayer,
    clock: Clock = Clock.systemUTC(),
) : CosmeticTickHandler {
    private class Photo(
        val owner: Player,
        val mannequin: CosmeticEntity<Mannequin>,
    )

    /** The key is the entity ID of the owner. */
    private val sessions = TimedSessions<Int, Photo>(clock)

    /**
     * Puts the mannequin where the player stands.
     *
     * @return false if the player is not visible, or if the entity is not
     * permitted here.
     */
    fun pose(
        player: Player,
        pose: PhotoPose,
    ): Boolean {
        // The mannequin would show where a hidden player is. After this, the player
        // can hide, for example to take the photo in spectator mode.
        if (!audience.isShown(player)) return false

        val location = player.location.apply { pitch = 0f }
        val mannequin = entities.spawn(location, Mannequin::class.java) { configure(it, player, pose) } ?: return false
        val photo = Photo(player, mannequin)
        sessions.start(player.entityId, photo, DURATION)?.mannequin?.remove()
        photo.show()
        return true
    }

    /**
     * Turns the mannequin to the player.
     *
     * @return false if there is no mannequin.
     */
    fun lookAt(player: Player): Boolean {
        val entity = sessions[player.entityId]?.mannequin?.takeIf { it.isValid }?.entity ?: return false
        if (entity.world != player.world) return false

        val from = entity.eyeLocation
        val direction = player.eyeLocation.toVector().subtract(from.toVector())
        if (direction.lengthSquared() < MIN_DISTANCE_SQUARED) return true

        val target = from.setDirection(direction)
        entity.setRotation(target.yaw, target.pitch)
        entity.bodyYaw = target.yaw
        return true
    }

    fun end(player: Player): Boolean {
        val photo = sessions.end(player.entityId) ?: return false
        photo.mannequin.remove()
        return true
    }

    override fun tick(frame: CosmeticFrame) {
        if (!frame.isEvery(FRAMES)) return

        sessions.endExpired().values.forEach { it.endWithMessage() }
        sessions.all.forEach { (key, session) ->
            val photo = session.value
            if (photo.isUsable()) {
                photo.show()
            } else {
                sessions.end(key)
                photo.endWithMessage()
            }
        }
    }

    private fun Photo.isUsable(): Boolean = owner.isOnline &&
        mannequin.isValid &&
        owner.location.isNear(mannequin.entity.location)

    private fun Photo.show() = mannequin.showTo(
        audience.viewersOfPlaced(owner, mannequin.entity.location, VIEW_RADIUS),
    )

    private fun Photo.endWithMessage() {
        mannequin.remove()
        if (owner.isOnline) owner.sendMessage(l10n.photo.ended)
    }

    private fun Location.isNear(other: Location) = world == other.world && distanceSquared(other) <= MAX_DISTANCE * MAX_DISTANCE

    companion object {
        val DURATION = 10.minutes

        /** If the owner goes farther away, the mannequin has no use. */
        const val MAX_DISTANCE = 64.0
        private const val VIEW_RADIUS = 64.0
        private const val MIN_DISTANCE_SQUARED = 0.01
        private const val FRAMES = 5
    }
}

private fun copyPlayer(
    mannequin: Mannequin,
    player: Player,
    pose: PhotoPose,
) {
    mannequin.profile = ResolvableProfile.resolvableProfile(player.playerProfile)
    mannequin.setSkinParts(player.getClientOption(ClientOption.SKIN_PARTS))
    mannequin.mainHand = player.mainHand
    mannequin.description = null
    mannequin.isImmovable = true
    mannequin.isCollidable = false
    mannequin.setGravity(false)
    mannequin.isSilent = true
    mannequin.setPose(pose.pose, true)
    mannequin.bodyYaw = player.bodyYaw
    // CosmeticEntityListener makes sure that nobody can take these copies.
    EQUIPMENT_SLOTS.forEach { mannequin.equipment.setItem(it, player.inventory.getItem(it).clone(), true) }
}

private val EQUIPMENT_SLOTS = listOf(
    EquipmentSlot.HEAD,
    EquipmentSlot.CHEST,
    EquipmentSlot.LEGS,
    EquipmentSlot.FEET,
    EquipmentSlot.HAND,
    EquipmentSlot.OFF_HAND,
)
