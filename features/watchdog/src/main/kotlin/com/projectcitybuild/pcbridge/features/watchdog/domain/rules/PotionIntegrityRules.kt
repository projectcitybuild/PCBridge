package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.PotionEffectInspection
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import java.util.logging.Logger

internal class InvalidPotionBaseTypeRule(
    override val severity: IntegritySeverity = IntegritySeverity.HIGH,
) : ItemIntegrityRule {
    override val identifier = "item.invalid_potion_base_type"

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        val potion = context.inspectPotion()
        if (!potion.isPotionBearing) return emptyList()

        return inspectBaseType(
            hasBaseType = potion.hasBaseType,
            baseType = potion.baseType,
            failure = potion.baseTypeFailure,
            customEffectCount = potion.customEffects.size,
            customEffectsFailure = potion.customEffectsFailure,
        )
    }

    internal fun inspectBaseType(
        hasBaseType: Boolean,
        baseType: String?,
        failure: String?,
        customEffectCount: Int,
        customEffectsFailure: Boolean,
    ): List<IntegrityRuleFinding> {
        val reason = when {
            failure != null -> failure
            hasBaseType && baseType == null -> "unreadable_base_type"
            !hasBaseType && customEffectCount == 0 && !customEffectsFailure ->
                "missing_base_type"
            else -> null
        } ?: return emptyList()

        return listOf(
            IntegrityRuleFinding(
                explanation = "Potion has an invalid or unreadable base type.",
                evidence = "base_type=${baseType ?: "unknown"},reason=$reason",
            ),
        )
    }
}

internal class InvalidPotionEffectRule(
    override val severity: IntegritySeverity = IntegritySeverity.HIGH,
) : ItemIntegrityRule {
    override val identifier = "item.invalid_potion_effect"

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        val potion = context.inspectPotion()
        if (!potion.isPotionBearing) return emptyList()
        return inspectEffects(potion.customEffects, potion.customEffectsFailure)
    }

    internal fun inspectEffects(
        effects: List<PotionEffectInspection>,
        effectsFailure: Boolean = false,
    ): List<IntegrityRuleFinding> {
        val findings = mutableListOf<IntegrityRuleFinding>()
        if (effectsFailure) {
            findings += IntegrityRuleFinding(
                explanation = "Potion custom effects could not be read safely.",
                evidence = "effect_index=unknown,reason=unreadable_custom_effects",
            )
        }

        findings += effects
            .filter { it.failure != null || (it.duration ?: 0) < 0 || (it.amplifier ?: 0) < 0 }
            .map { effect ->
                IntegrityRuleFinding(
                    explanation = "Potion contains a structurally invalid custom effect.",
                    evidence = effect.evidence(
                        reason = effect.failure ?: when {
                            (effect.duration ?: 0) < 0 -> "negative_duration"
                            else -> "negative_amplifier"
                        },
                    ),
                )
            }

        return findings.withTruncationMarker()
    }
}

internal class ExcessivePotionEffectRule(
    private val maximumAmplifier: Int = 10,
    private val maximumDurationTicks: Int = 720_000,
    private val maximumCustomEffects: Int = 8,
    private val maximumTotalEffects: Int? = null,
    override val severity: IntegritySeverity = IntegritySeverity.HIGH,
) : ItemIntegrityRule {
    override val identifier = "item.excessive_potion_effect"

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        val potion = context.inspectPotion()
        if (!potion.isPotionBearing) return emptyList()
        return inspectEffects(potion.customEffects, potion.allEffects)
    }

    internal fun inspectEffects(
        customEffects: List<PotionEffectInspection>,
        allEffects: List<PotionEffectInspection>,
    ): List<IntegrityRuleFinding> {
        val findings = mutableListOf<IntegrityRuleFinding>()
        if (customEffects.size > maximumCustomEffects) {
            findings += IntegrityRuleFinding(
                explanation = "Potion has more custom effects than the configured limit.",
                evidence = "custom_effect_count=${customEffects.size}," +
                    "maximum_custom_effects=$maximumCustomEffects",
            )
        }
        if (maximumTotalEffects != null && allEffects.size > maximumTotalEffects) {
            findings += IntegrityRuleFinding(
                explanation = "Potion has more total effects than the configured limit.",
                evidence = "total_effect_count=${allEffects.size}," +
                    "maximum_total_effects=$maximumTotalEffects",
            )
        }

        val excessive = allEffects.flatMap { effect ->
            buildList {
                if (effect.amplifier != null && effect.amplifier > maximumAmplifier) {
                    add(
                        IntegrityRuleFinding(
                            explanation = "Potion effect amplifier exceeds the configured limit.",
                            evidence = effect.evidence(
                                valueName = "amplifier",
                                value = effect.amplifier,
                                maximumName = "maximum_amplifier",
                                maximum = maximumAmplifier,
                            ),
                        ),
                    )
                }
                if (effect.duration != null && effect.duration > maximumDurationTicks) {
                    add(
                        IntegrityRuleFinding(
                            explanation = "Potion effect duration exceeds the configured limit.",
                            evidence = effect.evidence(
                                valueName = "duration_ticks",
                                value = effect.duration,
                                maximumName = "maximum_duration_ticks",
                                maximum = maximumDurationTicks,
                            ),
                        ),
                    )
                }
            }
        }
        val remainingCapacity = (MAX_EFFECT_FINDINGS - findings.size).coerceAtLeast(0)
        findings += excessive.take(remainingCapacity)
        if (excessive.size > remainingCapacity) {
            val last = findings.lastOrNull()
            if (last != null) {
                findings[findings.lastIndex] = last.copy(evidence = "${last.evidence},truncated=true")
            }
        }
        return findings.withTruncationMarker()
    }
}

internal class IncompatiblePotionEffectsRule(
    private val configuredPairs: List<RemoteConfigKeyValues.PotionEffectPair>,
    override val severity: IntegritySeverity = IntegritySeverity.MEDIUM,
) : ItemIntegrityRule {
    override val identifier = "item.incompatible_potion_effects"

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        if (configuredPairs.isEmpty()) return emptyList()
        val potion = context.inspectPotion()
        if (!potion.isPotionBearing) return emptyList()

        return inspectEffectIdentifiers(potion.allEffects.mapNotNull { it.identifier })
    }

    internal fun inspectEffectIdentifiers(identifiers: Iterable<String>): List<IntegrityRuleFinding> {
        val presentEffects = identifiers.toSet()
        val pairs = configuredPairs.mapNotNull { pair ->
            val first = normalizeEffectIdentifier(pair.first) ?: return@mapNotNull null
            val second = normalizeEffectIdentifier(pair.second) ?: return@mapNotNull null
            if (first == second) return@mapNotNull null
            val normalized = listOf(first, second).sorted()
            normalized to (first to second)
        }.distinctBy { it.first }

        val findings = pairs.asSequence()
            .filter { (_, pair) -> pair.first in presentEffects && pair.second in presentEffects }
            .take(MAX_EFFECT_FINDINGS + 1)
            .map { (_, pair) ->
                IntegrityRuleFinding(
                    explanation = "Potion contains a configured incompatible effect pair.",
                    evidence = "effect_pair=${pair.first}+${pair.second}",
                )
            }.toList()
        return findings.withTruncationMarker()
    }
}

internal class InvalidPotionMaterialRule(
    override val severity: IntegritySeverity = IntegritySeverity.HIGH,
) : ItemIntegrityRule {
    override val identifier = "item.invalid_potion_material"

    override fun inspect(
        item: ItemStack,
        context: ItemInspectionContext,
    ): List<IntegrityRuleFinding> {
        val potion = context.inspectPotion()
        return inspectMaterial(context.material, potion.hasPotionMeta)
    }

    internal fun inspectMaterial(
        material: Material?,
        hasPotionMeta: Boolean,
    ): List<IntegrityRuleFinding> {
        if (!hasPotionMeta || material in POTION_MATERIALS) return emptyList()
        return listOf(
            IntegrityRuleFinding(
                explanation = "Potion metadata is attached to an unsupported item material.",
                evidence = "material=${material?.key?.toString() ?: "unknown"}",
            ),
        )
    }

    private companion object {
        val POTION_MATERIALS = setOf(
            Material.POTION,
            Material.SPLASH_POTION,
            Material.LINGERING_POTION,
            Material.TIPPED_ARROW,
        )
    }
}

internal fun potionIntegrityRules(
    config: RemoteConfigKeyValues.ItemIntegrity,
    logger: Logger,
): List<ItemIntegrityRule> = buildList {
    config.invalidPotionBaseType
        .takeIf { it.enabled }
        ?.let {
            add(
                InvalidPotionBaseTypeRule(
                    severity = parseSeverity(it.severity, IntegritySeverity.HIGH, logger),
                ),
            )
        }
    config.invalidPotionEffect
        .takeIf { it.enabled }
        ?.let {
            add(
                InvalidPotionEffectRule(
                    severity = parseSeverity(it.severity, IntegritySeverity.HIGH, logger),
                ),
            )
        }
    config.excessivePotionEffect
        .takeIf { it.enabled }
        ?.let { policy ->
            val maximumAmplifier = nonNegative(
                policy.maxAmplifier,
                10,
                "max_amplifier",
                logger,
            )
            val maximumDuration = nonNegative(
                policy.maxDurationTicks,
                720_000,
                "max_duration_ticks",
                logger,
            )
            val maximumCustomEffects = nonNegative(
                policy.maxCustomEffects,
                8,
                "max_custom_effects",
                logger,
            )
            val maximumTotalEffects = policy.maxTotalEffects?.let {
                nonNegative(it, 0, "max_total_effects", logger)
            }
            add(
                ExcessivePotionEffectRule(
                    maximumAmplifier = maximumAmplifier,
                    maximumDurationTicks = maximumDuration,
                    maximumCustomEffects = maximumCustomEffects,
                    maximumTotalEffects = maximumTotalEffects,
                    severity = parseSeverity(policy.severity, IntegritySeverity.HIGH, logger),
                ),
            )
        }
    config.incompatiblePotionEffects
        .takeIf { it.enabled }
        ?.let {
            add(
                IncompatiblePotionEffectsRule(
                    configuredPairs = it.forbiddenPairs,
                    severity = parseSeverity(it.severity, IntegritySeverity.MEDIUM, logger),
                ),
            )
        }
    config.invalidPotionMaterial
        .takeIf { it.enabled }
        ?.let {
            add(
                InvalidPotionMaterialRule(
                    severity = parseSeverity(it.severity, IntegritySeverity.HIGH, logger),
                ),
            )
        }
}

private fun parseSeverity(
    value: String,
    default: IntegritySeverity,
    logger: Logger,
): IntegritySeverity = try {
    IntegritySeverity.valueOf(value.uppercase())
} catch (_: IllegalArgumentException) {
    logger.warning("Ignoring unknown watchdog potion rule severity '$value'; using ${default.wireValue()}.")
    default
}

private fun nonNegative(
    value: Int,
    default: Int,
    name: String,
    logger: Logger,
): Int {
    if (value >= 0) return value
    logger.warning("Ignoring negative watchdog potion limit '$name'; using $default.")
    return default
}

private fun normalizeEffectIdentifier(value: String?): String? {
    if (value == null) return null
    val normalized = value.trim().lowercase().let {
        if (':' in it) it else "minecraft:$it"
    }
    return normalized.takeIf { EFFECT_IDENTIFIER.matches(it) }
}

private fun PotionEffectInspection.evidence(
    reason: String? = null,
    valueName: String? = null,
    value: Int? = null,
    maximumName: String? = null,
    maximum: Int? = null,
): String = buildList {
    add("effect=${identifier ?: "unknown"}")
    add("effect_index=$index")
    reason?.let { add("reason=$it") }
    if (valueName != null && value != null) add("$valueName=$value")
    if (maximumName != null && maximum != null) add("$maximumName=$maximum")
}.joinToString(",")

private fun List<IntegrityRuleFinding>.withTruncationMarker(): List<IntegrityRuleFinding> {
    if (size <= MAX_EFFECT_FINDINGS) return this
    return take(MAX_EFFECT_FINDINGS).toMutableList().also { capped ->
        val lastIndex = capped.lastIndex
        capped[lastIndex] = capped[lastIndex].copy(evidence = "${capped[lastIndex].evidence},truncated=true")
    }
}

private const val MAX_EFFECT_FINDINGS = 16
private val EFFECT_IDENTIFIER = Regex("[a-z0-9._-]+:[a-z0-9/._-]+")
