package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import org.bukkit.inventory.ItemStack

data class InventoryItemReference(
    val location: String,
    val item: ItemStack,
)
