package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandActorType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandExecutionOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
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

class CommandExecutionOutboxHandlerTest {
    @Test
    fun `delivers the persisted command event as a single event batch`() = runTest {
        var delivered: MinecraftCommandExecutionAuditStoreRequest? = null
        val handler = CommandExecutionOutboxHandler(
            sendBatch = { request -> delivered = request },
        )
        val event = outboxEvent()

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        assertEquals(event.id, delivered?.events?.single()?.id)
    }

    @Test
    fun `only temporary API failures are retried`() = runTest {
        mapOf(
            IOException("offline") to OutboxDelivery.Retryable::class.java,
            httpFailure(429) to OutboxDelivery.Retryable::class.java,
            httpFailure(503) to OutboxDelivery.Retryable::class.java,
            httpFailure(400) to OutboxDelivery.PermanentFailure::class.java,
        ).forEach { (failure, expected) ->
            val handler = CommandExecutionOutboxHandler(sendBatch = { throw failure })

            assertInstanceOf(expected, handler.deliver(outboxEvent()), failure.toString())
        }
    }

    @Test
    fun `rejects invalid stored event identity without sending it`() = runTest {
        val event = outboxEvent().copy(payload = """{"id":"${UUID.randomUUID()}"}""")
        var sent = false
        val handler = CommandExecutionOutboxHandler(sendBatch = { sent = true })

        assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event))
        assertFalse(sent)
    }

    private fun httpFailure(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    private fun outboxEvent(): OutboxEvent {
        val eventId = UUID.randomUUID()
        val commandEvent = MinecraftCommandExecutionAuditStoreRequestEventsInner(
            id = eventId,
            playerUuid = null,
            elevationId = null,
            actorType = CommandActorType.console,
            commandRoot = "list",
            commandInput = "list",
            wasOp = false,
            outcome = CommandExecutionOutcome.unknown,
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
