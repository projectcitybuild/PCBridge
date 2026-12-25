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
 */
class PetStyle(
    val type: Class<out Mob>,
    val flies: Boolean = false,
    val configure: (Mob) -> Unit = {},
)

object PetSlots {
    /**
     * All pets are small. A large entity prevents a player from building behind it.
     */
    private val mobs = mapOf(
        "allay" to PetStyle(Allay::class.java, flies = true),
        "axolotl" to PetStyle(Axolotl::class.java),
        "bee" to PetStyle(Bee::class.java, flies = true),
        "cat" to PetStyle(Cat::class.java),
        "chicken" to PetStyle(Chicken::class.java),
        "fox" to PetStyle(Fox::class.java),
        "panda" to PetStyle(Panda::class.java),
        "parrot" to PetStyle(Parrot::class.java, flies = true),
        "rabbit" to PetStyle(Rabbit::class.java),
        "snow_fox" to PetStyle(Fox::class.java) { (it as Fox).foxType = Fox.Type.SNOW },
        "wolf" to PetStyle(Wolf::class.java),
    )

    val PET = CosmeticSlot("pet", "Pet") { it.choice("mob", mobs) }

    val all = listOf(PET)
}
