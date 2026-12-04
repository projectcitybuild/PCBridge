package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class AttributeModifierIntegrityData(
    val attributeKey: String?,
    val modifierKey: String?,
    val operation: String?,
    val value: Double,
)
