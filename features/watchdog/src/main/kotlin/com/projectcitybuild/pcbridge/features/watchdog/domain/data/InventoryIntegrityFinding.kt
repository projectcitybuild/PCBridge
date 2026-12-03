package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class InventoryIntegrityFinding(
    val ruleIdentifier: String,
    val explanation: String,
    val location: String,
    val itemFingerprint: String,
    val itemMetadata: Map<String, String>,
    val evidence: String,
)
