package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class InventoryScanLimits(
    val maxDepth: Int = 4,
    val maxItems: Int = 512,
    val maxFindings: Int = 20,
    val maxDurationNanos: Long = 10_000_000,
) {
    init {
        require(maxDepth >= 0)
        require(maxItems > 0)
        require(maxFindings > 0)
        require(maxDurationNanos > 0)
    }
}
