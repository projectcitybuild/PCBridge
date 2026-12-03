package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class InventoryScanResult(
    val findings: List<InventoryIntegrityFinding>,
    val inspectedItems: Int,
    val failedItems: Int,
    val truncated: Boolean,
)
