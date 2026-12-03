package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityData

object OutOfRangeEnchantmentLevelRule : InventoryIntegrityRule {
    override fun inspect(item: ItemIntegrityData): List<InventoryRuleFinding> = item.enchantments
        .filter { it.level !in it.minimumLevel..it.maximumLevel }
        .take(32)
        .map { enchantment ->
            InventoryRuleFinding(
                identifier = "item.enchantment_level_out_of_range",
                explanation = "Item has an enchantment level outside the supported range.",
                evidence = "enchantment=${enchantment.key},level=${enchantment.level}," +
                    "allowed=${enchantment.minimumLevel}..${enchantment.maximumLevel}",
            )
        }
}
