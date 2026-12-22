package com.projectcitybuild.pcbridge.features.watchdog.domain.integrity.rules

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.PotionEffectInspection
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.ExcessivePotionEffectRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.IncompatiblePotionEffectsRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidPotionBaseTypeRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidPotionEffectRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidPotionMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.potionIntegrityRules
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.logging.Logger

class PotionIntegrityRuleTest {
    @Test
    fun `base potion and custom effect only potion do not require a missing base`() {
        val rule = InvalidPotionBaseTypeRule()

        assertTrue(
            rule
                .inspectBaseType(
                    hasBaseType = true,
                    baseType = "minecraft:water",
                    failure = null,
                    customEffectCount = 0,
                    customEffectsFailure = false,
                ).isEmpty(),
        )
        assertTrue(
            rule
                .inspectBaseType(
                    hasBaseType = false,
                    baseType = null,
                    failure = null,
                    customEffectCount = 1,
                    customEffectsFailure = false,
                ).isEmpty(),
        )
        assertEquals(
            "base_type=unknown,reason=missing_base_type",
            rule.inspectBaseType(false, null, null, 0, false).single().evidence,
        )
        assertEquals(
            "base_type=unknown,reason=unknown_base_type",
            rule.inspectBaseType(true, null, "unknown_base_type", 0, false).single().evidence,
        )
    }

    @Test
    fun `negative duration amplifier and unknown effect type are structurally invalid`() {
        val rule = InvalidPotionEffectRule()
        assertTrue(rule.inspectEffects(listOf(effect())).isEmpty())

        val findings = rule.inspectEffects(
            listOf(
                effect(duration = -1),
                effect(amplifier = -1),
                effect(identifier = null, failure = "unknown_effect_type"),
            ),
        )

        assertEquals(3, findings.size)
        assertTrue(findings[0].evidence.contains("reason=negative_duration"))
        assertTrue(findings[1].evidence.contains("reason=negative_amplifier"))
        assertTrue(findings[2].evidence.contains("reason=unknown_effect_type"))
    }

    @Test
    fun `custom effect read failure is reported as an invalid effect`() {
        val findings = InvalidPotionEffectRule().inspectEffects(emptyList(), effectsFailure = true)

        assertEquals("effect_index=unknown,reason=unreadable_custom_effects", findings.single().evidence)
    }

    @Test
    fun `excessive rule allows exact boundaries and reports values above them`() {
        val rule = ExcessivePotionEffectRule(
            maximumAmplifier = 10,
            maximumDurationTicks = 100,
            maximumCustomEffects = 2,
        )
        val exact = effect(amplifier = 10, duration = 100)

        assertTrue(rule.inspectEffects(listOf(exact, exact), listOf(exact, exact)).isEmpty())

        val excessive = effect(amplifier = 11, duration = 101)
        val findings = rule.inspectEffects(listOf(excessive), listOf(excessive))

        assertEquals(2, findings.size)
        assertTrue(findings.any { it.evidence.contains("amplifier=11,maximum_amplifier=10") })
        assertTrue(findings.any { it.evidence.contains("duration_ticks=101,maximum_duration_ticks=100") })
    }

    @Test
    fun `custom and total effect counts use strict configured limits`() {
        val effects = List(3) { effect(index = it) }
        val atCustomLimit = ExcessivePotionEffectRule(maximumCustomEffects = 3)
        val aboveCustomLimit = ExcessivePotionEffectRule(maximumCustomEffects = 2)
        val totalLimit = ExcessivePotionEffectRule(
            maximumCustomEffects = 3,
            maximumTotalEffects = 2,
        )

        assertTrue(atCustomLimit.inspectEffects(effects, effects).isEmpty())
        assertEquals(
            "custom_effect_count=3,maximum_custom_effects=2",
            aboveCustomLimit.inspectEffects(effects, effects).single().evidence,
        )
        assertEquals(
            "total_effect_count=3,maximum_total_effects=2",
            totalLimit.inspectEffects(effects, effects).single().evidence,
        )
    }

    @Test
    fun `incompatible effect pairs are normalized and deduplicated`() {
        val rule = IncompatiblePotionEffectsRule(
            configuredPairs = listOf(
                RemoteConfigKeyValues.PotionEffectPair("minecraft:speed", "minecraft:strength"),
                RemoteConfigKeyValues.PotionEffectPair("STRENGTH", "SPEED"),
            ),
        )

        val findings = rule.inspectEffectIdentifiers(
            listOf("minecraft:speed", "minecraft:strength", "minecraft:speed"),
        )

        assertEquals(1, findings.size)
        assertEquals(
            "effect_pair=minecraft:speed+minecraft:strength",
            findings.single().evidence,
        )
        assertTrue(rule.inspectEffectIdentifiers(listOf("minecraft:speed")).isEmpty())
    }

    @Test
    fun `potion materials are accepted and potion metadata on other material is reported`() {
        val rule = InvalidPotionMaterialRule()
        val supportedMaterials = listOf(
            Material.POTION,
            Material.SPLASH_POTION,
            Material.LINGERING_POTION,
            Material.TIPPED_ARROW,
        )

        supportedMaterials.forEach { material ->
            assertTrue(rule.inspectMaterial(material, hasPotionMeta = true).isEmpty(), material.name)
        }
        assertEquals(
            "material=minecraft:stone",
            rule.inspectMaterial(Material.STONE, hasPotionMeta = true).single().evidence,
        )
        assertTrue(rule.inspectMaterial(Material.STONE, hasPotionMeta = false).isEmpty())
    }

    @Test
    fun `remote config controls potion rule enablement severity and limits`() {
        val configured = potionIntegrityRules(
            RemoteConfigKeyValues.ItemIntegrity(
                invalidPotionEffect = RemoteConfigKeyValues.RuleSettings(enabled = false),
                excessivePotionEffect = RemoteConfigKeyValues.ExcessivePotionEffect(
                    severity = "medium",
                    maxAmplifier = 3,
                    maxDurationTicks = 30,
                    maxCustomEffects = 1,
                ),
                incompatiblePotionEffects = RemoteConfigKeyValues.IncompatiblePotionEffects(
                    enabled = true,
                    forbiddenPairs = listOf(
                        RemoteConfigKeyValues.PotionEffectPair("speed", "strength"),
                    ),
                ),
            ),
            Logger.getLogger("PotionIntegrityRuleTest"),
        )

        assertFalse(configured.any { it.identifier == "item.invalid_potion_effect" })
        assertEquals(
            SecurityAlertSeverity.medium,
            configured.single { it.identifier == "item.excessive_potion_effect" }.severity,
        )
        assertTrue(configured.any { it.identifier == "item.incompatible_potion_effects" })
    }

    @Test
    fun `effect findings are bounded and show that some are missing`() {
        val effects = List(20) { effect(index = it, amplifier = 11) }

        val findings = ExcessivePotionEffectRule().inspectEffects(effects, effects)

        assertEquals(16, findings.size)
        assertTrue(findings.last().evidence.contains("truncated=true"))
    }

    private fun effect(
        index: Int = 0,
        identifier: String? = "minecraft:speed",
        duration: Int = 20,
        amplifier: Int = 0,
        failure: String? = null,
    ) = PotionEffectInspection(
        index = index,
        identifier = identifier,
        amplifier = amplifier,
        duration = duration,
        failure = failure,
    )
}
