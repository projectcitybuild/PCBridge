package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.potion.PotionEffectType
import org.bukkit.potion.PotionType

class ItemInspectionContext(
    val location: String,
    val isNested: Boolean,
    val nestingDepth: Int,
    val remainingInspectionBudget: Int,
    val material: Material?,
    val amount: Int,
    val maxStackSize: Int,
    val maxDurability: Int? = null,
    private val item: ItemStack,
    private val potionTypeIdentifier: (PotionType) -> String? = PotionInspection.Companion::registeredPotionTypeIdentifier,
    private val effectTypeIdentifier: (PotionEffectType) -> String? = PotionInspection.Companion::registeredEffectTypeIdentifier,
) {
    private val itemMeta by lazy(LazyThreadSafetyMode.NONE) {
        try {
            Result.success(item.itemMeta)
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
    private val potionInspection by lazy(LazyThreadSafetyMode.NONE) {
        PotionInspection.inspect(
            material = material,
            meta = readItemMeta().getOrThrow(),
            potionTypeIdentifier = potionTypeIdentifier,
            effectTypeIdentifier = effectTypeIdentifier,
        )
    }

    fun readItemMeta(): Result<ItemMeta?> = itemMeta

    internal fun inspectPotion(): PotionInspection = potionInspection

    fun materialIdentifier(): String? = material?.let {
        try {
            it.key.toString()
        } catch (_: Exception) {
            it.name.lowercase()
        }
    }
}
