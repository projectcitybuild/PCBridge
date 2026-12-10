package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.times
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class ItemTextAuditServiceTest {
    @Test
    fun `persists one event with the same stable ID in outbox and payload`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val id = UUID.fromString("e306d7a8-9194-44c0-9c0d-44d4986311bd")
        val service = ItemTextAuditService(
            outbox = outbox,
            clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC),
            eventIdGenerator = { id },
        )

        service.record(
            playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09"),
            playerName = "Builder",
            contentType = "sign",
            content = "Welcome",
            textFields = mapOf("sign.lines[0]" to "Welcome"),
            metadata = JsonObject().apply {
                addProperty("world_uuid", "world-id")
                addProperty("x", 1)
                addProperty("y", 2)
                addProperty("z", 3)
            },
        )

        val stored = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(stored.capture())
        val persisted = stored.firstValue
        val payload = JsonParser.parseString(persisted.payload).asJsonObject
        assertEquals(id, persisted.id)
        assertEquals("item.text.audit", persisted.eventType)
        assertEquals(Instant.parse("2026-12-01T00:00:30Z"), persisted.nextAttemptAt)
        assertEquals("item.text.audit:sign:world-id:1:2:3", persisted.coalescingKey)
        assertEquals(id.toString(), payload.get("event_id").asString)
        assertEquals("2026-12-01T00:00:00Z", payload.get("occurred_at").asString)
        assertEquals("sign", payload.get("content_type").asString)
        assertEquals(
            "Welcome",
            payload.getAsJsonObject("text_fields").get("sign.lines[0]").asString,
        )
        assertEquals(
            "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
            payload.getAsJsonObject("player").get("uuid").asString,
        )
        assertEquals("Builder", payload.getAsJsonObject("player").get("name").asString)
    }

    @Test
    fun `sign edits at the same location share a debounce key`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val service = ItemTextAuditService(
            outbox = outbox,
            clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC),
        )
        val metadata = JsonObject().apply {
            addProperty("world_uuid", "world-id")
            addProperty("x", 2)
            addProperty("y", 64)
            addProperty("z", 3)
        }

        service.record(
            playerUUID = UUID.randomUUID(),
            playerName = "Builder",
            contentType = "sign",
            content = "First",
            textFields = emptyMap(),
            metadata = metadata,
        )
        service.record(
            playerUUID = UUID.randomUUID(),
            playerName = "Builder",
            contentType = "sign",
            content = "Second",
            textFields = emptyMap(),
            metadata = metadata,
        )

        val stored = argumentCaptor<OutboxEvent>()
        verify(outbox, times(2)).enqueue(stored.capture())
        assertEquals(
            listOf(
                "item.text.audit:sign:world-id:2:64:3",
                "item.text.audit:sign:world-id:2:64:3",
            ),
            stored.allValues.map(OutboxEvent::coalescingKey),
        )
        assertEquals(
            listOf("First", "Second"),
            stored.allValues.map {
                JsonParser.parseString(it.payload).asJsonObject.get("content").asString
            },
        )
    }

    @Test
    fun `book edits share a debounce key per player`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val service = ItemTextAuditService(
            outbox = outbox,
            clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC),
        )
        val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
        val otherPlayerUUID = UUID.fromString("e306d7a8-9194-44c0-9c0d-44d4986311bd")

        listOf(playerUUID, playerUUID, otherPlayerUUID).forEachIndexed { index, player ->
            service.record(
                playerUUID = player,
                playerName = "Builder",
                contentType = "book",
                content = "Edit $index",
                textFields = emptyMap(),
                metadata = JsonObject(),
            )
        }

        val stored = argumentCaptor<OutboxEvent>()
        verify(outbox, times(3)).enqueue(stored.capture())
        assertEquals(
            listOf(
                "item.text.audit:book:$playerUUID",
                "item.text.audit:book:$playerUUID",
                "item.text.audit:book:$otherPlayerUUID",
            ),
            stored.allValues.map(OutboxEvent::coalescingKey),
        )
        assertEquals(
            listOf(
                Instant.parse("2026-12-01T00:00:05Z"),
                Instant.parse("2026-12-01T00:00:05Z"),
                Instant.parse("2026-12-01T00:00:05Z"),
            ),
            stored.allValues.map(OutboxEvent::nextAttemptAt),
        )
    }
}
