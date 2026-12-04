package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta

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
) {
    private val itemMeta by lazy(LazyThreadSafetyMode.NONE) {
        try {
            Result.success(item.itemMeta)
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    fun readItemMeta(): Result<ItemMeta?> = itemMeta

    fun materialIdentifier(): String? = material?.let {
        try {
            it.key.toString()
        } catch (_: Exception) {
            it.name.lowercase()
        }
    }
}
