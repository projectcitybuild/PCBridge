package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import org.bukkit.Material
import org.bukkit.Registry
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.potion.PotionType

internal class PotionInspection private constructor(
    val isPotionBearing: Boolean,
    val hasPotionMeta: Boolean,
    val hasBaseType: Boolean,
    val baseType: String?,
    val baseTypeFailure: String?,
    val customEffects: List<PotionEffectInspection>,
    val customEffectsFailure: Boolean,
    private val allEffectsReader: (() -> List<PotionEffectInspection>)?,
) {
    val allEffects: List<PotionEffectInspection> by lazy(LazyThreadSafetyMode.NONE) {
        allEffectsReader?.invoke().orEmpty()
    }

    companion object {
        private val potionMaterials = setOf(
            Material.POTION,
            Material.SPLASH_POTION,
            Material.LINGERING_POTION,
            Material.TIPPED_ARROW,
        )

        fun inspect(
            material: Material?,
            meta: ItemMeta?,
            potionTypeIdentifier: (PotionType) -> String? = ::registeredPotionTypeIdentifier,
            effectTypeIdentifier: (PotionEffectType) -> String? = ::registeredEffectTypeIdentifier,
        ): PotionInspection {
            val potionMeta = meta as? PotionMeta
            val isPotionBearing = material in potionMaterials || potionMeta != null
            if (!isPotionBearing) {
                return PotionInspection(
                    isPotionBearing = false,
                    hasPotionMeta = false,
                    hasBaseType = false,
                    baseType = null,
                    baseTypeFailure = null,
                    customEffects = emptyList(),
                    customEffectsFailure = false,
                    allEffectsReader = null,
                )
            }

            var hasBaseType = false
            var baseType: String? = null
            var baseTypeFailure: String? = null
            var customEffects = emptyList<PotionEffectInspection>()
            var customEffectsFailure = false

            if (potionMeta != null) {
                val baseTypePresent = try {
                    potionMeta.hasBasePotionType()
                } catch (_: Exception) {
                    baseTypeFailure = "unreadable_base_type"
                    null
                }
                hasBaseType = baseTypePresent == true
                if (baseTypePresent == true) {
                    val type = try {
                        potionMeta.basePotionType
                    } catch (_: Exception) {
                        null
                    }
                    if (type == null) {
                        baseTypeFailure = "unreadable_base_type"
                    } else {
                        baseType = potionTypeIdentifier(type)
                        if (baseType == null) baseTypeFailure = "unknown_base_type"
                    }
                }

                val effects = try {
                    potionMeta.customEffects
                } catch (_: Exception) {
                    null
                }
                if (effects == null) {
                    customEffectsFailure = true
                } else {
                    customEffects = effects.mapIndexed { index, effect ->
                        inspectEffect(index, effect, effectTypeIdentifier)
                    }
                }
            }

            return PotionInspection(
                isPotionBearing = true,
                hasPotionMeta = potionMeta != null,
                hasBaseType = hasBaseType,
                baseType = baseType,
                baseTypeFailure = baseTypeFailure,
                customEffects = customEffects,
                customEffectsFailure = customEffectsFailure,
                allEffectsReader = potionMeta?.let { meta ->
                    {
                        meta.allEffects.mapIndexed { index, effect ->
                            inspectEffect(index, effect, effectTypeIdentifier)
                        }
                    }
                },
            )
        }

        internal fun registeredPotionTypeIdentifier(type: PotionType): String? = try {
            if (Registry.POTION.get(type.key) === type) type.key.toString() else null
        } catch (_: Exception) {
            null
        }

        internal fun registeredEffectTypeIdentifier(type: PotionEffectType): String? = try {
            if (Registry.EFFECT.get(type.key) === type) type.key.toString() else null
        } catch (_: Exception) {
            null
        }

        private fun inspectEffect(
            index: Int,
            effect: PotionEffect,
            effectTypeIdentifier: (PotionEffectType) -> String?,
        ): PotionEffectInspection {
            var identifier: String? = null
            var amplifier: Int? = null
            var duration: Int? = null
            var failure: String? = null

            val type = try {
                effect.type
            } catch (_: Exception) {
                null
            }
            if (type == null) {
                failure = "unreadable_effect_type"
            } else {
                identifier = effectTypeIdentifier(type)
                if (identifier == null) failure = "unknown_effect_type"
            }

            amplifier = try {
                effect.amplifier
            } catch (_: Exception) {
                failure = failure ?: "unreadable_amplifier"
                null
            }
            duration = try {
                effect.duration
            } catch (_: Exception) {
                failure = failure ?: "unreadable_duration"
                null
            }
            if (amplifier == null || duration == null) {
                failure = failure ?: "unreadable_effect_data"
            }

            return PotionEffectInspection(
                index = index,
                identifier = identifier,
                amplifier = amplifier,
                duration = duration,
                failure = failure,
            )
        }
    }
}

internal data class PotionEffectInspection(
    val index: Int,
    val identifier: String?,
    val amplifier: Int?,
    val duration: Int?,
    val failure: String?,
)
