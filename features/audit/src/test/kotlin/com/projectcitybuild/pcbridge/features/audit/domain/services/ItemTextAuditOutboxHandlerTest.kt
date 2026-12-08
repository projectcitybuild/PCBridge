package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.ItemTextAuditEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.ItemTextAuditPlayer
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.UUID

class ItemTextAuditOutboxHandlerTest {
    @Test
    fun `delivers the persisted event with an unchanged ID on every attempt`() = runTest {
        val received = mutableListOf<ItemTextAuditEvent>()
        val handler = ItemTextAuditOutboxHandler(send = { received += it })
        val event = outboxEvent()

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        assertEquals(listOf(event.id.toString(), event.id.toString()), received.map { it.eventId })
    }

    @Test
    fun `retries transient transport failures`() = runTest {
        val handler = ItemTextAuditOutboxHandler(send = { throw IOException("offline") })

        assertEquals(
            OutboxDelivery.Retryable("Network failure while synchronizing item text audit"),
            handler.deliver(outboxEvent()),
        )
    }

    @Test
    fun `retries a server error`() = runTest {
        val failure = HttpException(Response.error<okhttp3.ResponseBody>(503, "".toResponseBody()))
        val handler = ItemTextAuditOutboxHandler(send = { throw failure })

        assertEquals(
            OutboxDelivery.Retryable("HTTP 503 while synchronizing item text audit"),
            handler.deliver(outboxEvent()),
        )
    }

    @Test
    fun `marks a permanent client error as failure`() = runTest {
        val failure = HttpException(Response.error<okhttp3.ResponseBody>(400, "".toResponseBody()))
        val handler = ItemTextAuditOutboxHandler(send = { throw failure })

        assertEquals(
            OutboxDelivery.PermanentFailure("HTTP 400 while synchronizing item text audit"),
            handler.deliver(outboxEvent()),
        )
    }

    @Test
    fun `does not retry a server validation rejection`() = runTest {
        val handler = ItemTextAuditOutboxHandler(
            send = { throw ResponseParserError.Validation("Invalid item content payload") },
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Invalid item content payload"),
            handler.deliver(outboxEvent()),
        )
    }

    @Test
    fun `rejects invalid stored payload without sending it`() = runTest {
        var sent = false
        val handler = ItemTextAuditOutboxHandler(send = { sent = true })
        val validEvent = outboxEvent()
        val invalidPayload = JsonParser.parseString(validEvent.payload).asJsonObject.apply {
            add("player", JsonObject().apply { addProperty("name", "Builder") })
        }
        val event = validEvent.copy(payload = invalidPayload.toString())

        assertEquals(
            OutboxDelivery.PermanentFailure("Stored item text audit event is invalid"),
            handler.deliver(event),
        )
        assertEquals(false, sent)
    }

    private fun outboxEvent(): OutboxEvent {
        val id = UUID.fromString("e306d7a8-9194-44c0-9c0d-44d4986311bd")
        val event = ItemTextAuditEvent(
            eventId = id.toString(),
            occurredAt = "2026-12-01T00:00:00Z",
            player = ItemTextAuditPlayer(
                uuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                name = "Builder",
            ),
            contentType = "item_rename",
            content = "Named item",
            textFields = mapOf("item.custom_name" to "Named item"),
            metadata = JsonObject().apply { addProperty("item_type", "STONE") },
        )
        return OutboxEvent(
            id = id,
            eventType = "item.text.audit",
            payload = Gson().toJson(event),
            payloadVersion = 1,
            createdAt = Instant.parse("2026-12-01T00:00:00Z"),
        )
    }
}
