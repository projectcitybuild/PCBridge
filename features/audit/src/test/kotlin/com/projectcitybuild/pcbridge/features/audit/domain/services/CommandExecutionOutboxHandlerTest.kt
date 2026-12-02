package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionBatchRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionEvent
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.Instant
import java.util.UUID

class CommandExecutionOutboxHandlerTest {
    @Test
    fun `delivers the persisted command event as a single event batch`() = runTest {
        var delivered: CommandExecutionBatchRequest? = null
        val handler = CommandExecutionOutboxHandler(
            sendBatch = { request -> delivered = request },
        )
        val event = outboxEvent()

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        assertEquals(event.id.toString(), delivered?.events?.single()?.id)
    }

    @Test
    fun `retries a server failure`() = runTest {
        val failure = HttpException(Response.error<okhttp3.ResponseBody>(503, "".toResponseBody()))
        val sendBatch: suspend (CommandExecutionBatchRequest) -> Unit = { throw failure }
        val handler = CommandExecutionOutboxHandler(sendBatch)

        assertEquals(
            OutboxDelivery.Retryable("HTTP 503 while synchronizing command execution"),
            handler.deliver(outboxEvent()),
        )
    }

    @Test
    fun `rejects invalid stored event identity without sending it`() = runTest {
        val event = outboxEvent().copy(payload = """{"id":"${UUID.randomUUID()}"}""")
        val sendBatch: suspend (CommandExecutionBatchRequest) -> Unit = { error("must not send invalid event") }
        val handler = CommandExecutionOutboxHandler(sendBatch)

        assertEquals(
            OutboxDelivery.PermanentFailure("Stored command execution event is invalid"),
            handler.deliver(event),
        )
    }

    private fun outboxEvent(): OutboxEvent {
        val eventId = UUID.randomUUID()
        val commandEvent = CommandExecutionEvent(
            id = eventId.toString(),
            playerUUID = null,
            elevationId = null,
            actorType = "console",
            commandRoot = "list",
            commandInput = "list",
            wasOp = false,
            outcome = "unknown",
            createdAt = Instant.EPOCH.toString(),
        )
        return OutboxEvent(
            id = eventId,
            eventType = "command.execution",
            payload = Gson().toJson(commandEvent),
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
    }
}
