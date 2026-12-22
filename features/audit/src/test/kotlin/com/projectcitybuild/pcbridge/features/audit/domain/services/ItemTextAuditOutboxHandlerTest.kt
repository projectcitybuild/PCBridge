package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ItemContentAuditMetadata
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest.ContentType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequestPlayer
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.UUID

class ItemTextAuditOutboxHandlerTest {
    @Test
    fun `delivers the persisted event with an unchanged ID on every attempt`() = runTest {
        val received = mutableListOf<StoreItemContentAuditRequest>()
        val handler = ItemTextAuditOutboxHandler(send = { received += it })
        val event = outboxEvent()

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        assertEquals(listOf(event.id, event.id), received.map { it.eventId })
    }

    @Test
    fun `only temporary API failures are retried`() = runTest {
        mapOf(
            IOException("offline") to OutboxDelivery.Retryable::class.java,
            httpFailure(429) to OutboxDelivery.Retryable::class.java,
            httpFailure(503) to OutboxDelivery.Retryable::class.java,
            httpFailure(400) to OutboxDelivery.PermanentFailure::class.java,
            ResponseParserError.Validation("Invalid content") to OutboxDelivery.PermanentFailure::class.java,
        ).forEach { (failure, expected) ->
            val handler = ItemTextAuditOutboxHandler(send = { throw failure })

            assertInstanceOf(expected, handler.deliver(outboxEvent()), failure.toString())
        }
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

        assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event))
        assertFalse(sent)
    }

    private fun httpFailure(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    private fun outboxEvent(): OutboxEvent {
        val id = UUID.fromString("e306d7a8-9194-44c0-9c0d-44d4986311bd")
        val event = StoreItemContentAuditRequest(
            eventId = id,
            occurredAt = "2026-12-01T00:00:00Z",
            player = StoreItemContentAuditRequestPlayer(
                uuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                name = "Builder",
            ),
            contentType = ContentType.item_rename,
            content = "Named item",
            textFields = mapOf("item.custom_name" to "Named item"),
            metadata = ItemContentAuditMetadata(itemType = "STONE"),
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
