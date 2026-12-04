package com.projectcitybuild.pcbridge.features.watchdog.domain.data

data class IntegrityFinding(
    val ruleIdentifier: String,
    val severity: IntegritySeverity,
    val explanation: String,
    val location: String,
    val itemFingerprint: String,
    val itemMetadata: Map<String, String>,
    val evidence: String,
)

enum class IntegritySeverity {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL,
    ;

    fun wireValue(): String = name.lowercase()
}
