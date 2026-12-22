package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity

data class IntegrityFinding(
    val ruleIdentifier: String,
    val severity: SecurityAlertSeverity,
    val explanation: String,
    val location: String,
    val itemFingerprint: String,
    val itemMetadata: Map<String, String>,
    val evidence: String,
)
