package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.inventory.ItemStack

object OutOfRangeStackSizeRule : ItemIntegrityRule {
    override val identifier = "item.stack_size_out_of_range"
    override val severity = SecurityAlertSeverity.high

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        if (context.maxStackSize >= 1 && context.amount in 1..context.maxStackSize) return emptyList()
        return listOf(
            IntegrityRuleFinding(
                explanation = "Item amount is outside its supported stack size.",
                evidence = "amount=${context.amount},max_stack_size=${context.maxStackSize}",
            ),
        )
    }
}
