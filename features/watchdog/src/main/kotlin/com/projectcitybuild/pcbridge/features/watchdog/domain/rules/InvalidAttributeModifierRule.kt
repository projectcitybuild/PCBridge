package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.AttributeModifierIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.attribute.Attribute
import org.bukkit.inventory.ItemStack

object InvalidAttributeModifierRule : ItemIntegrityRule {
    override val identifier = "item.invalid_attribute_modifier"
    override val severity = IntegritySeverity.HIGH

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        val modifiers = context.readItemMeta().getOrThrow()?.attributeModifiers ?: return emptyList()
        return inspect(
            modifiers.entries().map { (attribute, modifier) ->
                val value = modifier.amount
                val attributeKey = attribute?.key?.toString()
                val modifierKey = modifier.key.toString()
                AttributeModifierIntegrityData(
                    attributeKey = attributeKey,
                    modifierKey = modifierKey,
                    operation = modifier.operation.name,
                    value = value,
                )
            },
        )
    }

    fun inspect(modifiers: List<AttributeModifierIntegrityData>): List<IntegrityRuleFinding> = modifiers
        .filter { modifier ->
            !modifier.value.isFinite() ||
                !modifier.attributeKey.isValidNamespacedKey() ||
                !modifier.modifierKey.isValidNamespacedKey() ||
                modifier.operation !in VALID_OPERATIONS
        }.map { modifier ->
            IntegrityRuleFinding(
                explanation = "Attribute modifier contains invalid data.",
                evidence = "attribute=${modifier.attributeKey ?: "unknown"}," +
                    "modifier=${modifier.modifierKey ?: "unknown"}," +
                    "operation=${modifier.operation ?: "unknown"},value=${modifier.value}",
            )
        }.distinctBy { it.evidence }
        .take(MAX_FINDINGS_PER_ITEM)

    private fun String?.isValidNamespacedKey(): Boolean {
        if (this == null) return false
        val parts = split(':', limit = 2)
        return parts.size == 2 &&
            parts[0].matches(NAMESPACE_PATTERN) &&
            parts[1].matches(KEY_PATTERN)
    }

    private val NAMESPACE_PATTERN = Regex("[a-z0-9._-]+")
    private val KEY_PATTERN = Regex("[a-z0-9/._-]+")
    private val VALID_OPERATIONS = setOf("ADD_NUMBER", "ADD_SCALAR", "MULTIPLY_SCALAR_1")

    private const val MAX_FINDINGS_PER_ITEM = 8
}
