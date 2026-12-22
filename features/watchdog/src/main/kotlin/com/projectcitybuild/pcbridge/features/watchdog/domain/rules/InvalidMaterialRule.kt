package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.inventory.ItemStack

object InvalidMaterialRule : ItemIntegrityRule {
    override val identifier = "item.invalid_material"
    override val severity = SecurityAlertSeverity.high

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        val material = context.material
        val isItem = material?.takeUnless { it.name in AIR_MATERIAL_NAMES }?.isItem
        return inspect(material?.name, isItem, context.amount)
    }

    fun inspect(
        materialName: String?,
        isItem: Boolean?,
        amount: Int,
    ): List<IntegrityRuleFinding> {
        val isAir = materialName in AIR_MATERIAL_NAMES
        val invalid = materialName == null ||
            if (isAir) amount > 0 else isItem != true
        if (!invalid) return emptyList()

        return listOf(
            IntegrityRuleFinding(
                explanation = "Item stack has an invalid or non-item material.",
                evidence = "material=${materialName ?: "unknown"},amount=$amount",
            ),
        )
    }

    private val AIR_MATERIAL_NAMES = setOf("AIR", "CAVE_AIR", "VOID_AIR")
}
