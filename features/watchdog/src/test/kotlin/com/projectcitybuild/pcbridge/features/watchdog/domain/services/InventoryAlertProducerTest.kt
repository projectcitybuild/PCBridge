package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.logging.Logger

class InventoryAlertProducerTest {
    private val playerId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000")
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
        whenever(it.name).thenReturn("Player")
    }
    private val clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00.123456789Z"), ZoneOffset.UTC)
    private val logger = Logger.getLogger("InventoryAlertProducerTest")

    @Test
    fun `does not queue an alert when the scan has no findings`() = runTest {
        val outbox = mock<ReliableEventOutbox>()
        val producer = InventoryAlertProducer(outbox, logger, clock)

        assertEquals(null, producer.report(player, IntegrityScanResult(emptyList(), 10, 0, false, 0)))
        verify(outbox, never()).enqueue(any())
    }

    @Test
    fun `queues one grouped alert with the agreed payload and stable deduplication key`() = runTest {
        val outbox = mock<ReliableEventOutbox>()
        val producer = InventoryAlertProducer(outbox, logger, clock)
        val findings = listOf(
            finding(rule = "item.stack_size_out_of_range"),
            finding(rule = "item.enchantment_level_out_of_range"),
        )

        val firstId = producer.report(player, IntegrityScanResult(findings, 1, 0, false, 0))
        val firstEvent = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(firstEvent.capture())
        val firstJson = JsonParser.parseString(firstEvent.firstValue.payload).asJsonObject
        val contractFixture = JsonParser
            .parseString(
                javaClass.getResource("/security-alert-payload-contract.json")!!.readText(),
            ).asJsonObject
        val evidence = firstJson.getAsJsonObject("evidence")
        val findingsJson = evidence.getAsJsonArray("findings")
        val firstFindingJson = findingsJson[0].asJsonObject

        assertEquals(contractFixture.keySet(), firstJson.keySet())
        assertEquals(firstId.toString(), firstJson.get("event_id").asString)
        assertEquals("inventory.invalid_item", firstJson.get("type").asString)
        assertEquals("watchdog.invalid_item", firstJson.get("detector").asString)
        assertEquals("high", firstJson.get("severity").asString)
        assertEquals("2026-12-01T00:00:00.123456789Z", firstJson.get("occurred_at").asString)
        assertEquals(playerId.toString(), firstJson.getAsJsonObject("player").get("uuid").asString)
        assertTrue(firstJson.has("title"))
        assertTrue(firstJson.has("description"))
        assertTrue(firstJson.has("deduplication_key"))
        assertTrue(evidence.isJsonObject)
        assertTrue(evidence.get("findings").isJsonArray)
        assertEquals(contractFixture.getAsJsonObject("evidence").keySet(), evidence.keySet())
        assertEquals(2, findingsJson.size())
        assertFalse(evidence.get("truncated").asBoolean)
        assertEquals(2, evidence.get("included_findings").asInt)
        assertEquals(2, evidence.get("total_findings").asInt)
        assertEquals(0, evidence.get("omitted_findings").asInt)
        assertEquals(
            contractFixture
                .getAsJsonObject("evidence")
                .getAsJsonArray("findings")[0]
                .asJsonObject
                .keySet(),
            firstFindingJson.keySet(),
        )
        assertEquals("item.stack_size_out_of_range", firstFindingJson.get("rule_identifier").asString)
        assertEquals("high", firstFindingJson.get("severity").asString)
        assertEquals(
            "minecraft:stone",
            firstFindingJson.getAsJsonObject("item_metadata").get("material").asString,
        )
        assertFalse(firstJson.has("server_id"))
        assertTrue(
            firstEvent.firstValue.payload
                .toByteArray(Charsets.UTF_8)
                .size <= 48 * 1024,
        )

        producer.report(
            player,
            IntegrityScanResult(
                findings.map { it.copy(location = "armor[1]") },
                1,
                0,
                false,
                0,
            ),
        )
        val secondEvent = argumentCaptor<OutboxEvent>()
        verify(outbox, times(2)).enqueue(secondEvent.capture())
        val secondJson = JsonParser.parseString(secondEvent.allValues[1].payload).asJsonObject
        assertNotEquals(
            firstJson.get("deduplication_key").asString,
            secondJson.get("deduplication_key").asString,
        )
        assertNotEquals(firstJson.get("event_id").asString, secondJson.get("event_id").asString)
    }

    @Test
    fun `truncates oversized multibyte metadata to fit evidence and request budgets`() = runTest {
        val outbox = mock<ReliableEventOutbox>()
        val producer = InventoryAlertProducer(outbox, logger, clock)
        val metadata = (0 until 8).associate { "field_$it" to "界".repeat(256) }
        val findings = (0 until 10).map { index ->
            finding(rule = "item.test_$index").copy(itemMetadata = metadata)
        }

        producer.report(player, IntegrityScanResult(findings, 1, 0, false, 0))

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        val payload = JsonParser.parseString(event.firstValue.payload).asJsonObject
        val evidence = payload.getAsJsonObject("evidence")
        val evidenceBytes = evidence.toString().toByteArray(Charsets.UTF_8).size
        val payloadBytes = event.firstValue.payload
            .toByteArray(Charsets.UTF_8)
            .size
        val firstMetadata = evidence
            .getAsJsonArray("findings")[0]
            .asJsonObject
            .getAsJsonObject("item_metadata")
        val firstFinding = evidence.getAsJsonArray("findings")[0].asJsonObject

        assertTrue(evidence.get("truncated").asBoolean)
        assertEquals(10, evidence.get("included_findings").asInt)
        assertEquals(10, evidence.get("total_findings").asInt)
        assertEquals(0, evidence.get("omitted_findings").asInt)
        assertEquals("item.test_0", firstFinding.get("rule_identifier").asString)
        assertEquals("high", firstFinding.get("severity").asString)
        assertTrue(firstMetadata.size() < metadata.size)
        assertTrue(evidenceBytes <= 32 * 1024)
        assertTrue(payloadBytes <= 48 * 1024)
    }

    @Test
    fun `reports findings omitted by the existing finding count cap`() = runTest {
        val outbox = mock<ReliableEventOutbox>()
        val producer = InventoryAlertProducer(outbox, logger, clock)
        val findings = (0 until 25).map { finding(rule = "item.test_$it") }

        producer.report(player, IntegrityScanResult(findings, 1, 0, false, 0))

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        val evidence = JsonParser
            .parseString(event.firstValue.payload)
            .asJsonObject
            .getAsJsonObject("evidence")

        assertTrue(evidence.get("truncated").asBoolean)
        assertEquals(20, evidence.get("included_findings").asInt)
        assertEquals(25, evidence.get("total_findings").asInt)
        assertEquals(5, evidence.get("omitted_findings").asInt)
    }

    private fun finding(rule: String = "item.stack_size_out_of_range") = IntegrityFinding(
        ruleIdentifier = rule,
        severity = IntegritySeverity.HIGH,
        explanation = "Invalid item property",
        location = "inventory[0]",
        itemFingerprint = "fingerprint-1",
        itemMetadata = mapOf("material" to "minecraft:stone"),
        evidence = "amount=65,max_stack_size=64",
    )
}
