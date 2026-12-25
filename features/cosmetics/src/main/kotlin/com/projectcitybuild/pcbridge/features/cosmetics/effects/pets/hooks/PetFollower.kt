package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetMotion
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetPose
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetStyle
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticFollowers
import com.projectcitybuild.pcbridge.features.cosmetics.entities.isCosmetic
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.entity.Ageable
import org.bukkit.entity.Breedable
import org.bukkit.entity.Entity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import kotlin.math.abs
import kotlin.math.floor
import kotlin.random.Random

/**
 * Moves the pets. They are mobs without AI, thus they do nothing without this
 * class.
 *
 * A pet follows its owner. When the owner rests, the pet also rests, or walks
 * around behind them.
 */
class PetFollower(
    private val loadouts: Loadouts,
    private val audience: CosmeticAudience,
    entities: CosmeticEntities,
    private val random: Random = Random.Default,
    private val showAffection: (Mob, List<Player>) -> Unit = ::showHearts,
) : CosmeticTickHandler {
    private val followers = CosmeticFollowers<PetStyle, Mob>(entities, typeOf = { it.type }) { style, mob ->
        mob.setAI(false)
        mob.setGravity(false)
        mob.isSilent = true
        mob.isCollidable = false
        mob.canPickupItems = false
        // If not, the pet uses the space for animals that the world has.
        mob.removeWhenFarAway = false
        (mob as? Ageable)?.setBaby()
        (mob as? Breedable)?.ageLock = true
        style.configure(mob)
    }

    /** What a pet does now. */
    private class Activity(
        val owner: Player,
        var idleSince: Long,
    ) {
        var petId: Int? = null
        var pose = PetPose.STANDING
        var spot: PetMotion.Spot? = null
        var nextStrollAt = 0L
        var canStrokeAt = 0L
    }

    /** The key is the entity ID of the owner. */
    private val activities = mutableMapOf<Int, Activity>()
    private var frameNumber = 0L

    override fun tick(frame: CosmeticFrame) {
        frameNumber = frame.number
        activities.keys.retainAll(frame.players.map { it.player.entityId }.toSet())
        followers.update(
            frame = frame,
            // A pet cannot follow a player who uses an elytra.
            styleOf = { owner ->
                loadouts.worn(owner.player.uniqueId, PetSlots.PET)?.takeIf { owner.movement != Movement.GLIDING }
            },
            positionOf = { owner, pet -> nextLocation(frame, owner, pet) },
        )
    }

    /**
     * Shows that the pet likes [player]. A pet that sleeps wakes up.
     */
    fun stroke(
        player: Player,
        entity: Entity,
    ) {
        if (!entity.isCosmetic()) return
        val activity = activities.values.find { it.petId == entity.entityId } ?: return
        val pet = entity as? Mob ?: return
        val viewers = audience.viewersOf(activity.owner)
        // A modified client can send a click for a pet that it cannot see.
        if (player !in viewers || frameNumber < activity.canStrokeAt) return

        activity.canStrokeAt = frameNumber + STROKE_COOLDOWN
        if (activity.pose == PetPose.SLEEPING) {
            activity.idleSince = frameNumber - PetPose.SITS_AFTER
            loadouts.worn(activity.owner.uniqueId, PetSlots.PET)?.let { activity.showPose(pet, it) }
        }
        showAffection(pet, viewers)
    }

    private fun nextLocation(
        frame: CosmeticFrame,
        owner: FramePlayer,
        pet: Mob?,
    ): Location {
        val at = owner.location
        val style = loadouts.worn(owner.player.uniqueId, PetSlots.PET)
        val flies = style?.flies == true
        val groundY = { x: Double, z: Double -> if (flies) at.y + HOVER_HEIGHT else floorY(at, x, z) ?: at.y }

        if (pet == null) {
            // A new entity stands, thus the previous activity is not correct.
            activities[owner.player.entityId] = Activity(owner.player, idleSince = frame.number)
            return PetMotion.beside(at.x, at.z, at.yaw, groundY).toLocation(at)
        }

        val activity = activities.getOrPut(owner.player.entityId) { Activity(owner.player, idleSince = frame.number) }
        activity.petId = pet.entityId
        if (owner.movement != Movement.IDLE) {
            activity.idleSince = frame.number
            activity.spot = null
        }
        if (style != null) activity.showPose(pet, style)

        val current = pet.location
        val position = PetMotion.Position(current.x, current.y, current.z, current.yaw)
        val spot = if (style != null && style.pose == null) activity.strollSpot(frame, at, flies) else null
        val next = if (spot != null) {
            PetMotion.stroll(position, spot, groundY)
        } else {
            PetMotion.next(position, ownerX = at.x, ownerY = at.y, ownerZ = at.z, groundY = groundY)
        }
        return next.toLocation(at)
    }

    /** Changes the entity only for a new pose, because each change goes to the viewers. */
    private fun Activity.showPose(
        pet: Mob,
        style: PetStyle,
    ) {
        val next = PetPose.after(frameNumber - idleSince)
        if (next == pose) return
        pose = next
        style.pose?.invoke(pet, next)
    }

    /**
     * Gets where the pet walks while its owner rests, or null if it must follow
     * the owner.
     */
    private fun Activity.strollSpot(
        frame: CosmeticFrame,
        owner: Location,
        flies: Boolean,
    ): PetMotion.Spot? {
        if (pose == PetPose.STANDING) return null
        if (frame.load != CosmeticLoad.FULL || frame.number < nextStrollAt) return spot

        nextStrollAt = frame.number + random.nextLong(MIN_STROLL_FRAMES, MAX_STROLL_FRAMES)
        val candidate = PetMotion.spotBehind(owner.x, owner.z, owner.yaw, random)
        val floor = if (flies) owner.y else floorY(owner, candidate.x, candidate.z)
        // If not, the pet would climb a wall or walk off an edge.
        if (floor != null && abs(floor - owner.y) <= MAX_STROLL_STEP) spot = candidate
        return spot
    }

    private fun PetMotion.Position.toLocation(owner: Location) = Location(owner.world, x, y, z, yaw, 0f)

    /**
     * Finds the floor near the height of the owner, or null if there is none, for
     * example when the owner flies.
     */
    private fun floorY(
        owner: Location,
        x: Double,
        z: Double,
    ): Double? {
        val blockX = floor(x).toInt()
        val blockZ = floor(z).toInt()
        if (!owner.world.isChunkLoaded(blockX shr 4, blockZ shr 4)) return null

        val top = owner.blockY + 1
        for (y in top downTo top - GROUND_SEARCH) {
            val block = owner.world.getBlockAt(blockX, y, blockZ)
            if (!block.isPassable) return block.boundingBox.maxY
        }
        return null
    }

    private companion object {
        const val HOVER_HEIGHT = 1.4
        const val GROUND_SEARCH = 5
        const val STROKE_COOLDOWN = 10L
        const val MIN_STROLL_FRAMES = 40L
        const val MAX_STROLL_FRAMES = 120L
        const val MAX_STROLL_STEP = 1.0
    }
}

private fun showHearts(
    pet: Mob,
    viewers: List<Player>,
) {
    val location = pet.location.add(0.0, pet.height, 0.0)
    val sound = pet.ambientSound
    viewers.forEach { viewer ->
        viewer.spawnParticle(Particle.HEART, location, HEARTS, HEART_SPREAD, HEART_SPREAD, HEART_SPREAD, 0.0)
        // The pet is silent, thus it cannot make the sound.
        if (sound != null) viewer.playSound(location, sound, SoundCategory.PLAYERS, VOLUME, BABY_PITCH)
    }
}

private const val HEARTS = 3
private const val HEART_SPREAD = 0.25
private const val VOLUME = 0.5f
private const val BABY_PITCH = 1.5f
