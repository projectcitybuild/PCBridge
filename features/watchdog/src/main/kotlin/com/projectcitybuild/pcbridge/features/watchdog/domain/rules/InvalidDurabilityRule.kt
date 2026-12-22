package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable

object InvalidDurabilityRule : ItemIntegrityRule {
    override val identifier = "item.invalid_durability"
    override val severity = SecurityAlertSeverity.high

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        // Not all materials can have durability. Without this check,
        // we would be flagging items with maxDurability = 0 as invalid.
        val maximumDamage = context.maxDurability ?: context.material?.maxDurability?.toInt() ?: 0
        if (maximumDamage <= 0) return emptyList()

        val meta = context.readItemMeta().getOrThrow() as? Damageable
            ?: return emptyList()

        val damage = meta.damage
        if (damage in 0..maximumDamage) {
            return emptyList()
        }

        return listOf(
            IntegrityRuleFinding(
                explanation = "Item has damage data outside the material's supported range.",
                evidence = "damage=$damage,max_durability=$maximumDamage",
            ),
        )
    }
}
