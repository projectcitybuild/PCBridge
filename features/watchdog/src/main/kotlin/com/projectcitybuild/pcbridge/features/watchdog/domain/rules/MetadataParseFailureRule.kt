package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.inventory.ItemStack

object MetadataParseFailureRule : ItemIntegrityRule {
    override val identifier = "item.metadata_parse_failure"
    override val severity = SecurityAlertSeverity.high

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> = emptyList()

    fun inspectionFailure(failure: Exception) = IntegrityRuleFinding(
        explanation = "Item metadata could not be inspected.",
        evidence = "exception=${failure.javaClass.simpleName}",
    )
}
