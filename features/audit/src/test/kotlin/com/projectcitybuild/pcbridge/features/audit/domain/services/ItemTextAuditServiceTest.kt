package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ItemContentAuditMetadata
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest.ContentType
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class ItemTextAuditServiceTest {
    private val now = Instant.parse("2026-12-01T00:00:00Z")
    private val outbox = mock<ReliableEventOutbox>()
    private val service = ItemTextAuditService(outbox, Clock.fixed(now, ZoneOffset.UTC))
    private val builder = UUID.randomUUID()
    private val otherBuilder = UUID.randomUUID()
    private val overworld = UUID.randomUUID()
    private val nether = UUID.randomUUID()

    @Test
    fun `stored payload identifies the event, player and text`() = runTest {
        val event = record(
            player = builder,
            contentType = ContentType.sign,
            metadata = signAt(x = 1),
            textFields = mapOf("sign.lines[0]" to "Welcome"),
        )

        val payload = JsonParser.parseString(event.payload).asJsonObject
        assertEquals("item.text.audit", event.eventType)
        assertEquals(event.id.toString(), payload.get("event_id").asString)
        assertEquals(now.toString(), payload.get("occurred_at").asString)
        assertEquals("sign", payload.get("content_type").asString)
        assertEquals("Welcome", payload.getAsJsonObject("text_fields").get("sign.lines[0]").asString)
        assertEquals(builder.toString(), payload.getAsJsonObject("player").get("uuid").asString)
    }

    @Test
    fun `edits of one sign replace each other, but edits of other signs do not`() = runTest {
        val first = record(builder, ContentType.sign, signAt(x = 1))
        val sameSign = record(otherBuilder, ContentType.sign, signAt(x = 1))
        val otherSign = record(builder, ContentType.sign, signAt(x = 2))
        val otherWorld = record(builder, ContentType.sign, signAt(x = 1, world = nether))

        assertNotNull(first.coalescingKey)
        assertEquals(first.coalescingKey, sameSign.coalescingKey)
        assertNotEquals(first.coalescingKey, otherSign.coalescingKey)
        assertNotEquals(first.coalescingKey, otherWorld.coalescingKey)
        assertTrue(first.nextAttemptAt > now)
    }

    @Test
    fun `book edits of one player replace each other, but edits of other players do not`() = runTest {
        val first = record(builder, ContentType.book)
        val samePlayer = record(builder, ContentType.book)
        val otherPlayer = record(otherBuilder, ContentType.book)

        assertNotNull(first.coalescingKey)
        assertEquals(first.coalescingKey, samePlayer.coalescingKey)
        assertNotEquals(first.coalescingKey, otherPlayer.coalescingKey)
        assertTrue(first.nextAttemptAt > now)
    }

    @Test
    fun `events that do not identify one object are never replaced`() = runTest {
        assertNull(record(builder, ContentType.item_rename).coalescingKey)
        assertNull(record(builder, ContentType.sign, metadata = ItemContentAuditMetadata()).coalescingKey)
    }

    private suspend fun record(
        player: UUID,
        contentType: ContentType,
        metadata: ItemContentAuditMetadata = ItemContentAuditMetadata(),
        textFields: Map<String, String> = emptyMap(),
    ): OutboxEvent {
        service.record(
            playerUUID = player,
            playerName = "Builder",
            contentType = contentType,
            content = "Text",
            textFields = textFields,
            metadata = metadata,
        )
        val stored = argumentCaptor<OutboxEvent>()
        verify(outbox, atLeastOnce()).enqueue(stored.capture())
        return stored.lastValue
    }

    private fun signAt(
        x: Int,
        world: UUID = overworld,
    ) = ItemContentAuditMetadata(
        worldUuid = world,
        x = x.toDouble(),
        y = 64.0,
        z = 3.0,
    )
}
