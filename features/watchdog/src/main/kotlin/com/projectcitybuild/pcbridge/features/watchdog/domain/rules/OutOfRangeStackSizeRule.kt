package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityData

object OutOfRangeStackSizeRule : InventoryIntegrityRule {
    override fun inspect(item: ItemIntegrityData): List<InventoryRuleFinding> {
        if (item.maxStackSize >= 1 && item.amount in 1..item.maxStackSize) {
            return emptyList()
        }
        return listOf(
            InventoryRuleFinding(
                identifier = "item.stack_size_out_of_range",
                explanation = "Item amount is outside its supported stack size.",
                evidence = "amount=${item.amount},max_stack_size=${item.maxStackSize}",
            ),
        )
    }
}
