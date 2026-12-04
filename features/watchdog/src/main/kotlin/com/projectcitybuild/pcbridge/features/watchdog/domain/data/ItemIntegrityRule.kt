package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import org.bukkit.inventory.ItemStack

interface ItemIntegrityRule {
    val identifier: String

    val severity: IntegritySeverity

    fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding>
}

data class IntegrityRuleFinding(
    val explanation: String,
    val evidence: String,
)
