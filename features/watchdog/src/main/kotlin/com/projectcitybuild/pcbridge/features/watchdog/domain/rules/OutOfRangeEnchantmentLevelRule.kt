package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.EnchantmentIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.inventory.ItemStack

object OutOfRangeEnchantmentLevelRule : ItemIntegrityRule {
    override val identifier = "item.enchantment_level_out_of_range"
    override val severity = SecurityAlertSeverity.high

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> = inspect(
        item.enchantments.entries.map { (enchantment, level) ->
            EnchantmentIntegrityData(
                key = enchantment.key.toString(),
                level = level,
                minimumLevel = enchantment.startLevel,
                maximumLevel = enchantment.maxLevel,
            )
        },
    )

    fun inspect(enchantments: List<EnchantmentIntegrityData>): List<IntegrityRuleFinding> = enchantments
        .filter { it.level !in it.minimumLevel..it.maximumLevel }
        .take(MAX_ENCHANTMENTS_PER_ITEM)
        .map { enchantment ->
            IntegrityRuleFinding(
                explanation = "Item has an enchantment level outside the supported range.",
                evidence = "enchantment=${enchantment.key},level=${enchantment.level}," +
                    "allowed=${enchantment.minimumLevel}..${enchantment.maximumLevel}",
            )
        }

    private const val MAX_ENCHANTMENTS_PER_ITEM = 32
}
