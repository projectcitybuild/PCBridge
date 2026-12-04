package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import org.bukkit.entity.Player
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Clock
import java.util.UUID
import java.util.logging.Logger

class InventoryAlertProducer(
    private val outbox: ReliableEventOutbox,
    private val logger: Logger,
    private val clock: Clock = Clock.systemUTC(),
) : InventoryAlertReporter {
    override suspend fun report(
        player: Player,
        result: IntegrityScanResult,
    ): UUID? {
        val findings = result.findings.take(MAX_EVIDENCE_FINDINGS)
        if (findings.isEmpty()) return null

        logger.info("Watchdog found ${result.findings.size} invalid inventory finding(s)")

        val eventId = UUID.randomUUID()
        val payload = AlertPayload(
            eventId = eventId.toString(),
            type = ALERT_TYPE,
            detector = DETECTOR,
            severity = "high",
            occurredAt = clock.instant().toString(),
            player = AlertPlayer(
                uuid = player.uniqueId.toString(),
                name = player.name.take(MAX_TEXT_LENGTH),
            ),
            title = "Invalid inventory item detected",
            description = "${result.findings.size} invalid inventory finding(s) were detected."
                .take(MAX_TEXT_LENGTH),
            deduplicationKey = deduplicationKey(player.uniqueId, findings),
            evidence = AlertEvidencePayload(
                findings = emptyList(),
                truncated = true,
                includedFindings = 0,
                totalFindings = result.findings.size,
                omittedFindings = result.findings.size,
            ),
        )
        val payloadJson = serializeWithinBudgets(payload, findings, result)
        outbox.enqueue(
            OutboxEvent(
                id = eventId,
                eventType = ALERT_TYPE,
                payload = payloadJson,
                payloadVersion = PAYLOAD_VERSION,
                createdAt = clock.instant(),
            ),
        )
        return eventId
    }

    private fun deduplicationKey(
        playerId: UUID,
        findings: List<IntegrityFinding>,
    ): String {
        val identities = findings
            .map {
                "${it.itemFingerprint}|${it.ruleIdentifier}|${it.location}|${it.evidence}|${it.severity.wireValue()}"
            }.distinct()
            .sorted()
            .joinToString("|")
        val canonical = "$ALERT_TYPE|$playerId|$identities"
        return sha256Hex(canonical)
    }

    private fun serializeWithinBudgets(
        payload: AlertPayload,
        findings: List<IntegrityFinding>,
        result: IntegrityScanResult,
    ): String {
        val wasAlreadyTruncated = result.truncated ||
            result.findings.size > findings.size ||
            findings.any(::hasBoundedFindingFields)
        val metadataBudgets = listOf(
            MetadataBudget(MAX_METADATA_FIELDS, MAX_TEXT_LENGTH),
            MetadataBudget(4, 128),
            MetadataBudget(2, 64),
            MetadataBudget(1, 32),
            MetadataBudget(0, 0),
        )

        for ((index, metadataBudget) in metadataBudgets.withIndex()) {
            val evidence = evidencePayload(
                findings = findings,
                totalFindings = result.findings.size,
                metadataBudget = metadataBudget,
                truncated = wasAlreadyTruncated || index > 0,
            )
            val candidate = payload.copy(evidence = evidence)
            val serialized = GSON.toJson(candidate)
            if (fitsBudgets(serialized, evidence)) {
                logEvidenceTruncation(evidence)
                return serialized
            }
        }

        val noMetadataBudget = metadataBudgets.last()
        for (includedCount in findings.size - 1 downTo 0) {
            val evidence = evidencePayload(
                findings = findings.take(includedCount),
                totalFindings = result.findings.size,
                metadataBudget = noMetadataBudget,
                truncated = true,
            )
            val candidate = payload.copy(evidence = evidence)
            val serialized = GSON.toJson(candidate)
            if (fitsBudgets(serialized, evidence)) {
                logEvidenceTruncation(evidence)
                return serialized
            }
        }

        val summaryEvidence = evidencePayload(
            findings = emptyList(),
            totalFindings = result.findings.size,
            metadataBudget = noMetadataBudget,
            truncated = true,
        )
        val summaryPayload = GSON.toJson(payload.copy(evidence = summaryEvidence))
        if (!fitsBudgets(summaryPayload, summaryEvidence)) {
            logger.severe("A minimal inventory alert exceeds the configured request size budget.")
            throw IllegalStateException("Minimal inventory alert exceeds the request size budget.")
        }

        logEvidenceTruncation(summaryEvidence)
        return summaryPayload
    }

    private fun evidencePayload(
        findings: List<IntegrityFinding>,
        totalFindings: Int,
        metadataBudget: MetadataBudget,
        truncated: Boolean,
    ): AlertEvidencePayload {
        val alertFindings = findings.map { finding ->
            AlertEvidence(
                ruleIdentifier = finding.ruleIdentifier.take(MAX_TEXT_LENGTH),
                severity = finding.severity.wireValue(),
                explanation = finding.explanation.take(MAX_TEXT_LENGTH),
                location = finding.location.take(MAX_LOCATION_LENGTH),
                itemFingerprint = finding.itemFingerprint.take(MAX_FINGERPRINT_LENGTH),
                itemMetadata = finding.itemMetadata.entries
                    .take(metadataBudget.maxFields)
                    .associate { (key, value) ->
                        key.take(MAX_TEXT_LENGTH) to value.take(metadataBudget.maxValueLength)
                    },
                evidence = finding.evidence.take(MAX_TEXT_LENGTH),
            )
        }

        return AlertEvidencePayload(
            findings = alertFindings,
            truncated = truncated || findings.size < totalFindings,
            includedFindings = alertFindings.size,
            totalFindings = totalFindings,
            omittedFindings = (totalFindings - alertFindings.size).coerceAtLeast(0),
        )
    }

    private fun hasBoundedFindingFields(finding: IntegrityFinding): Boolean = finding.ruleIdentifier.length > MAX_TEXT_LENGTH ||
        finding.explanation.length > MAX_TEXT_LENGTH ||
        finding.location.length > MAX_LOCATION_LENGTH ||
        finding.itemFingerprint.length > MAX_FINGERPRINT_LENGTH ||
        finding.itemMetadata.size > MAX_METADATA_FIELDS ||
        finding.itemMetadata.any { (key, value) ->
            key.length > MAX_TEXT_LENGTH || value.length > MAX_TEXT_LENGTH
        } ||
        finding.evidence.length > MAX_TEXT_LENGTH

    private fun fitsBudgets(
        serializedPayload: String,
        evidence: AlertEvidencePayload,
    ): Boolean = GSON.toJson(evidence).toByteArray(StandardCharsets.UTF_8).size <= MAX_EVIDENCE_BYTES &&
        serializedPayload.toByteArray(StandardCharsets.UTF_8).size <= MAX_REQUEST_BYTES

    private fun logEvidenceTruncation(evidence: AlertEvidencePayload) {
        if (evidence.truncated) {
            logger.warning(
                "Inventory alert evidence was truncated: included ${evidence.includedFindings} of " +
                    "${evidence.totalFindings} finding(s).",
            )
        }
    }

    private data class AlertPayload(
        val eventId: String,
        val type: String,
        val detector: String,
        val severity: String,
        val occurredAt: String,
        val player: AlertPlayer,
        val title: String,
        val description: String,
        val deduplicationKey: String,
        val evidence: AlertEvidencePayload,
    )

    private data class AlertEvidencePayload(
        val findings: List<AlertEvidence>,
        val truncated: Boolean,
        val includedFindings: Int,
        val totalFindings: Int,
        val omittedFindings: Int,
    )

    private data class MetadataBudget(
        val maxFields: Int,
        val maxValueLength: Int,
    )

    private data class AlertPlayer(
        val uuid: String,
        val name: String,
    )

    private data class AlertEvidence(
        val ruleIdentifier: String,
        val severity: String,
        val explanation: String,
        val location: String,
        val itemFingerprint: String,
        val itemMetadata: Map<String, String>,
        val evidence: String,
    )

    private companion object {
        const val ALERT_TYPE = "inventory.invalid_item"
        const val DETECTOR = "watchdog.invalid_item"
        const val PAYLOAD_VERSION = 1
        const val MAX_EVIDENCE_FINDINGS = 20
        const val MAX_METADATA_FIELDS = 8
        const val MAX_TEXT_LENGTH = 256
        const val MAX_LOCATION_LENGTH = 96
        const val MAX_FINGERPRINT_LENGTH = 64
        const val MAX_EVIDENCE_BYTES = 32 * 1024
        const val MAX_REQUEST_BYTES = 48 * 1024

        val GSON = GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .disableHtmlEscaping()
            .create()
    }
}

private fun sha256Hex(value: String): String {
    val digest = MessageDigest
        .getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
