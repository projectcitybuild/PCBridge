package com.projectcitybuild.pcbridge.features.watchdog.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity

data class WatchdogAlert(
    val type: String,
    val detector: String,
    val title: String,
    val description: String,
    val chatMessage: String,
    val findings: List<IntegrityFinding> = emptyList(),
    val findingsTruncated: Boolean = false,
    val connectionFlagged: Boolean = false,
    val deduplicationKey: String? = null,
    val severity: SecurityAlertSeverity = SecurityAlertSeverity.high,
)
