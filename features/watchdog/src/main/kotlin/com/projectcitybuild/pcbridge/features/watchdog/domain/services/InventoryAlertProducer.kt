package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryIntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryScanResult
import org.bukkit.entity.Player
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
        result: InventoryScanResult,
    ): UUID? {
        val findings = result.findings.take(MAX_EVIDENCE_FINDINGS)
        if (findings.isEmpty()) return null

        logger.info("Watchdog found ${findings.size} invalid inventory finding(s)")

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
            description = "${findings.size} invalid inventory finding(s) were detected."
                .take(MAX_TEXT_LENGTH),
            deduplicationKey = deduplicationKey(player.uniqueId, findings),
            evidence = AlertEvidencePayload(
                findings = findings.map { finding ->
                    AlertEvidence(
                        ruleIdentifier = finding.ruleIdentifier.take(MAX_TEXT_LENGTH),
                        explanation = finding.explanation.take(MAX_TEXT_LENGTH),
                        location = finding.location.take(MAX_LOCATION_LENGTH),
                        itemFingerprint = finding.itemFingerprint,
                        itemMetadata = finding.itemMetadata.entries
                            .take(MAX_METADATA_FIELDS)
                            .associate { (key, value) ->
                                key.take(MAX_TEXT_LENGTH) to value.take(MAX_TEXT_LENGTH)
                            },
                        evidence = finding.evidence.take(MAX_TEXT_LENGTH),
                    )
                },
            ),
        )
        outbox.enqueue(
            OutboxEvent(
                id = eventId,
                eventType = ALERT_TYPE,
                payload = GSON.toJson(payload),
                payloadVersion = PAYLOAD_VERSION,
                createdAt = clock.instant(),
            ),
        )
        return eventId
    }

    private fun deduplicationKey(
        playerId: UUID,
        findings: List<InventoryIntegrityFinding>,
    ): String {
        val identities = findings
            .map { "${it.itemFingerprint}|${it.ruleIdentifier}" }
            .distinct()
            .sorted()
            .joinToString("|")
        val canonical = "$ALERT_TYPE|$playerId|$identities"
        return sha256Hex(canonical)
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
    )

    private data class AlertPlayer(
        val uuid: String,
        val name: String,
    )

    private data class AlertEvidence(
        val ruleIdentifier: String,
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

        val GSON = GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .disableHtmlEscaping()
            .create()
    }
}
