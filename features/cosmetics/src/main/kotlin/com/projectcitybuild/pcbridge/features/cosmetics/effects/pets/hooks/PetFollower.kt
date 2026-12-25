package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetMotion
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetStyle
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticFollowers
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import org.bukkit.Location
import org.bukkit.entity.Ageable
import org.bukkit.entity.Breedable
import org.bukkit.entity.Mob
import kotlin.math.floor

/**
 * Moves the pets. They are mobs without AI, thus they do nothing without this
 * class.
 */
class PetFollower(
    private val wardrobe: Wardrobe,
    entities: CosmeticEntities,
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

    override fun tick(frame: CosmeticFrame) = followers.update(
        frame = frame,
        // A pet cannot follow a player who uses an elytra.
        styleOf = { owner ->
            wardrobe.worn(owner.player.uniqueId, PetSlots.PET)?.takeIf { owner.movement != Movement.GLIDING }
        },
        positionOf = ::nextLocation,
    )

    private fun nextLocation(
        owner: FramePlayer,
        pet: Mob?,
    ): Location {
        val at = owner.location
        val flies = wardrobe.worn(owner.player.uniqueId, PetSlots.PET)?.flies == true
        val groundY = { x: Double, z: Double -> if (flies) at.y + HOVER_HEIGHT else groundY(at, x, z) }

        val next = if (pet == null) {
            PetMotion.beside(at.x, at.z, at.yaw, groundY)
        } else {
            val current = pet.location
            PetMotion.next(
                pet = PetMotion.Position(current.x, current.y, current.z, current.yaw),
                ownerX = at.x,
                ownerY = at.y,
                ownerZ = at.z,
                groundY = groundY,
            )
        }
        return Location(at.world, next.x, next.y, next.z, next.yaw, 0f)
    }

    /**
     * Finds the floor near the height of the owner. If there is none, for example
     * when the owner flies, the pet stays at the height of the owner.
     */
    private fun groundY(
        owner: Location,
        x: Double,
        z: Double,
    ): Double {
        val blockX = floor(x).toInt()
        val blockZ = floor(z).toInt()
        if (!owner.world.isChunkLoaded(blockX shr 4, blockZ shr 4)) return owner.y

        val top = owner.blockY + 1
        for (y in top downTo top - GROUND_SEARCH) {
            val block = owner.world.getBlockAt(blockX, y, blockZ)
            if (!block.isPassable) return block.boundingBox.maxY
        }
        return owner.y
    }

    private companion object {
        const val HOVER_HEIGHT = 1.4
        const val GROUND_SEARCH = 5
    }
}
