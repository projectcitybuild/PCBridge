package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import org.bukkit.inventory.ItemStack

interface ItemIntegrityRule {
    val identifier: String

    val severity: SecurityAlertSeverity

    fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding>
}

data class IntegrityRuleFinding(
    val explanation: String,
    val evidence: String,
)
