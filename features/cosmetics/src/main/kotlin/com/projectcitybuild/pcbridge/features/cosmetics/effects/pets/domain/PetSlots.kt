package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import org.bukkit.entity.Allay
import org.bukkit.entity.Axolotl
import org.bukkit.entity.Bee
import org.bukkit.entity.Cat
import org.bukkit.entity.Chicken
import org.bukkit.entity.Fox
import org.bukkit.entity.Mob
import org.bukkit.entity.Panda
import org.bukkit.entity.Parrot
import org.bukkit.entity.Rabbit
import org.bukkit.entity.Wolf

/**
 * @param flies True if the pet stays in the air.
 * @param pose Shows a pose. If null, the mob has no pose for a rest, and walks
 * around near the owner.
 */
class PetStyle(
    val type: Class<out Mob>,
    val flies: Boolean = false,
    val pose: ((Mob, PetPose) -> Unit)? = null,
    val configure: (Mob) -> Unit = {},
)

object PetSlots {
    /**
     * All pets are small. A large entity prevents a player from building behind it.
     */
    private val mobs = mapOf(
        "allay" to PetStyle(Allay::class.java, flies = true, pose = ::poseAllay),
        "axolotl" to PetStyle(Axolotl::class.java),
        "bee" to PetStyle(Bee::class.java, flies = true),
        "cat" to PetStyle(Cat::class.java, pose = ::poseCat),
        "chicken" to PetStyle(Chicken::class.java),
        "fox" to PetStyle(Fox::class.java, pose = ::poseFox),
        "panda" to PetStyle(Panda::class.java, pose = ::posePanda),
        "parrot" to PetStyle(Parrot::class.java, flies = true),
        "rabbit" to PetStyle(Rabbit::class.java),
        "snow_fox" to PetStyle(Fox::class.java, pose = ::poseFox) { (it as Fox).foxType = Fox.Type.SNOW },
        "wolf" to PetStyle(Wolf::class.java, pose = ::poseWolf),
    )

    val PET = CosmeticSlot("pet", "Pet") { it.choice("mob", mobs) }

    val all = listOf(PET)
}

/** An allay cannot sit, thus it dances. */
private fun poseAllay(
    mob: Mob,
    pose: PetPose,
) {
    mob as Allay
    if (pose == PetPose.STANDING) mob.stopDancing() else mob.startDancing()
}

private fun poseCat(
    mob: Mob,
    pose: PetPose,
) {
    mob as Cat
    mob.isSitting = pose == PetPose.SITTING
    mob.isLyingDown = pose == PetPose.SLEEPING
}

private fun poseFox(
    mob: Mob,
    pose: PetPose,
) {
    mob as Fox
    mob.isSitting = pose == PetPose.SITTING
    mob.isSleeping = pose == PetPose.SLEEPING
}

private fun posePanda(
    mob: Mob,
    pose: PetPose,
) {
    mob as Panda
    mob.isSitting = pose == PetPose.SITTING
    mob.isOnBack = pose == PetPose.SLEEPING
}

/** A wolf has no pose for sleep. */
private fun poseWolf(
    mob: Mob,
    pose: PetPose,
) {
    mob as Wolf
    mob.isSitting = pose != PetPose.STANDING
}
