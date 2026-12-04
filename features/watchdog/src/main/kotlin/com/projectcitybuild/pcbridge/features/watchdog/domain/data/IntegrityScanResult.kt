package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class IntegrityScanResult(
    val findings: List<IntegrityFinding>,
    val inspectedItems: Int,
    val failedItems: Int,
    val truncated: Boolean,
    val durationNanos: Long,
)
