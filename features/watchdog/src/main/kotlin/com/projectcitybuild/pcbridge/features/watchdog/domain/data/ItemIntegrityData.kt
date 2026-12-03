package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class ItemIntegrityData(
    val material: String,
    val amount: Int,
    val maxStackSize: Int,
    val enchantments: List<EnchantmentIntegrityData>,
)
