package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import org.bukkit.entity.Player
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Clock
import java.util.UUID
import java.util.logging.Logger

class OutboxAlerter(
    private val outbox: ReliableEventOutbox,
    private val logger: Logger,
    private val clock: Clock = Clock.systemUTC(),
) : AlertReporter {
    override suspend fun alert(
        player: Player,
        alert: WatchdogAlert,
    ): UUID? {
        val eventId = UUID.randomUUID()
        val occurredAt = clock.instant()
        val findings = alert.findings.take(MAX_EVIDENCE_FINDINGS)
        val payload = AlertPayload(
            eventId = eventId.toString(),
            type = alert.type,
            detector = alert.detector,
            severity = alert.severity,
            occurredAt = occurredAt.toString(),
            player = AlertPlayer(
                uuid = player.uniqueId.toString(),
                name = player.name.take(MAX_TEXT_LENGTH),
            ),
            title = alert.title.take(MAX_TEXT_LENGTH),
            description = alert.description
                .take(MAX_TEXT_LENGTH),
            deduplicationKey = deduplicationKey(player.uniqueId, alert, findings, eventId),
            evidence = AlertEvidencePayload(
                findings = emptyList(),
                truncated = alert.findingsTruncated || alert.findings.size > findings.size,
                includedFindings = 0,
                totalFindings = alert.findings.size,
                omittedFindings = alert.findings.size,
                connectionFlagged = alert.connectionFlagged.takeIf { it },
            ),
        )
        val payloadJson = serializeWithinBudgets(
            payload = payload,
            findings = findings,
            totalFindings = alert.findings.size,
            findingsTruncated = alert.findingsTruncated,
        )
        if (!fitsBudgets(payloadJson, payload.evidence)) {
            logger.severe("An alert exceeds the configured request size budget.")
            throw IllegalStateException("Alert exceeds the configured request size budget.")
        }

        outbox.enqueue(
            OutboxEvent(
                id = eventId,
                eventType = alert.type,
                payload = payloadJson,
                payloadVersion = PAYLOAD_VERSION,
                createdAt = occurredAt,
            ),
        )
        return eventId
    }

    private fun deduplicationKey(
        playerId: UUID,
        alert: WatchdogAlert,
        findings: List<IntegrityFinding>,
        eventId: UUID,
    ): String = alert.deduplicationKey ?: if (findings.isEmpty()) {
        sha256Hex("${alert.type}|$eventId")
    } else {
        val identities = findings
            .map {
                "${it.itemFingerprint}|${it.ruleIdentifier}|${it.location}|${it.evidence}|${it.severity.wireValue()}"
            }.distinct()
            .sorted()
            .joinToString("|")
        sha256Hex("${alert.type}|$playerId|$identities")
    }

    private fun serializeWithinBudgets(
        payload: AlertPayload,
        findings: List<IntegrityFinding>,
        totalFindings: Int,
        findingsTruncated: Boolean,
    ): String {
        val wasAlreadyTruncated = findingsTruncated ||
            totalFindings > findings.size ||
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
                totalFindings = totalFindings,
                metadataBudget = metadataBudget,
                truncated = wasAlreadyTruncated || index > 0,
                connectionFlagged = payload.evidence.connectionFlagged,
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
                totalFindings = totalFindings,
                metadataBudget = noMetadataBudget,
                truncated = true,
                connectionFlagged = payload.evidence.connectionFlagged,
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
            totalFindings = totalFindings,
            metadataBudget = noMetadataBudget,
            truncated = true,
            connectionFlagged = payload.evidence.connectionFlagged,
        )
        val summaryPayload = GSON.toJson(payload.copy(evidence = summaryEvidence))
        if (!fitsBudgets(summaryPayload, summaryEvidence)) {
            logger.severe("A minimal alert exceeds the configured request size budget.")
            throw IllegalStateException("Minimal alert exceeds the request size budget.")
        }

        logEvidenceTruncation(summaryEvidence)
        return summaryPayload
    }

    private fun evidencePayload(
        findings: List<IntegrityFinding>,
        totalFindings: Int,
        metadataBudget: MetadataBudget,
        truncated: Boolean,
        connectionFlagged: Boolean?,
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
            connectionFlagged = connectionFlagged,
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
                "Alert evidence was truncated: included ${evidence.includedFindings} of " +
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
        val connectionFlagged: Boolean? = null,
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
