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
            metadata = JsonObject().apply { addProperty("x", 1) },
        )

        val stored = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(stored.capture())
        val persisted = stored.firstValue
        val payload = JsonParser.parseString(persisted.payload).asJsonObject
        assertEquals(id, persisted.id)
        assertEquals("item.text.audit", persisted.eventType)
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
}
