package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import org.bukkit.inventory.ItemStack
import java.util.logging.Logger

internal class ConfiguredInventoryIntegrityRule(
    private val delegate: ItemIntegrityRule,
    private val enabled: Boolean,
    override val severity: IntegritySeverity,
) : ItemIntegrityRule {
    override val identifier: String
        get() = delegate.identifier

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> = if (enabled) {
        delegate.inspect(item, context)
    } else {
        emptyList()
    }
}

internal fun watchdogItemIntegrityRules(
    config: RemoteConfigKeyValues.ItemIntegrity,
    logger: Logger,
): List<ItemIntegrityRule> = listOf(
    configuredRule(
        InvalidMaterialRule,
        config.invalidMaterial,
        logger,
    ),
    configuredRule(
        InvalidDurabilityRule,
        config.invalidDurability,
        logger,
    ),
    configuredRule(
        InvalidAttributeModifierRule,
        config.invalidAttributeModifier,
        logger,
    ),
    configuredRule(
        OutOfRangeStackSizeRule,
        config.stackSizeOutOfRange,
        logger,
    ),
    configuredRule(
        OutOfRangeEnchantmentLevelRule,
        config.enchantmentLevelOutOfRange,
        logger,
    ),
) + potionIntegrityRules(config, logger)

private fun configuredRule(
    rule: ItemIntegrityRule,
    settings: RemoteConfigKeyValues.RuleSettings,
    logger: Logger,
): ItemIntegrityRule = ConfiguredInventoryIntegrityRule(
    delegate = rule,
    enabled = settings.enabled,
    severity = parseIntegritySeverity(settings.severity, rule.severity, logger),
)

internal fun parseIntegritySeverity(
    value: String?,
    default: IntegritySeverity,
    logger: Logger,
): IntegritySeverity {
    val severity = value?.uppercase()?.let {
        try {
            IntegritySeverity.valueOf(it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    if (severity != null) return severity
    logger.warning("Ignoring unknown watchdog integrity rule severity '$value'; using ${default.wireValue()}.")
    return default
}
