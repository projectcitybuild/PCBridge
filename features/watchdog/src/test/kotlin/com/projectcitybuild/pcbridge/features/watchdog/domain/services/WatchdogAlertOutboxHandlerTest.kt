package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerAlertHttpService
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger

class WatchdogAlertOutboxHandlerTest {
    @Test
    fun `retries transient failures using the same persisted event identity and payload`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val event = alertEvent()
        whenever(service.createAlert(event.payload)).thenAnswer { throw IOException("offline") }
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))

        assertEquals(OutboxDelivery.Retryable("Network failure while delivering inventory alert"), handler.deliver(event))
        assertEquals(OutboxDelivery.Retryable("Network failure while delivering inventory alert"), handler.deliver(event))
        verify(service, times(2)).createAlert(event.payload)
    }

    @Test
    fun `treats 409 and 422 acknowledgements as permanent failures`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))
        var responseCode = 409
        whenever(service.createAlert(any())).thenAnswer {
            throw HttpException(
                Response.error<Any>(
                    responseCode,
                    """{}""".toResponseBody("application/json".toMediaType()),
                ),
            )
        }
        listOf(409, 422).forEach { code ->
            responseCode = code
            assertEquals(
                OutboxDelivery.PermanentFailure("HTTP $code while delivering inventory alert"),
                handler.deliver(alertEvent()),
            )
        }
    }

    @Test
    fun `retries timeout and rate limit responses`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))
        var responseCode = 408
        whenever(service.createAlert(any())).thenAnswer {
            throw HttpException(
                Response.error<Any>(
                    responseCode,
                    """{}""".toResponseBody("application/json".toMediaType()),
                ),
            )
        }

        listOf(408, 429).forEach { code ->
            responseCode = code
            assertEquals(
                OutboxDelivery.Retryable("HTTP $code while delivering inventory alert"),
                handler.deliver(alertEvent()),
            )
        }
    }

    @Test
    fun `retries server errors and rejects malformed persisted payloads`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))
        whenever(service.createAlert(any())).thenAnswer {
            throw HttpException(
                Response.error<Any>(
                    503,
                    """{}""".toResponseBody("application/json".toMediaType()),
                ),
            )
        }
        assertEquals(
            OutboxDelivery.Retryable("HTTP 503 while delivering inventory alert"),
            handler.deliver(alertEvent()),
        )

        val invalid = alertEvent().copy(payload = """{"event_id":"other","type":"inventory.invalid_item"}""")
        assertEquals(
            OutboxDelivery.PermanentFailure("Stored inventory alert is invalid"),
            handler.deliver(invalid),
        )
        verify(service, never()).createAlert("""{"event_id":"other","type":"inventory.invalid_item"}""")
    }

    @Test
    fun `successful acknowledgement returns delivered`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))

        assertEquals(OutboxDelivery.Delivered, handler.deliver(alertEvent()))
    }

    @Test
    fun `delivers flagged connection alerts through the shared security alert service`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))
        val event = connectionAlertEvent()

        assertEquals(setOf("inventory.invalid_item", "player.connection_flagged"), handler.eventTypes)
        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        verify(service).createAlert(event.payload)
    }

    @Test
    fun `retries transient failures for flagged connection alerts`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val event = connectionAlertEvent()
        whenever(service.createAlert(event.payload)).thenAnswer { throw IOException("offline") }
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))

        assertEquals(
            OutboxDelivery.Retryable("Network failure while delivering flagged connection alert"),
            handler.deliver(event),
        )
        verify(service).createAlert(event.payload)
    }

    @Test
    fun `rejects evidence that is not an object containing a findings array`() = runTest {
        val service = mock<ServerAlertHttpService>()
        val handler = WatchdogAlertOutboxHandler(service, Logger.getLogger("WatchdogAlertOutboxHandlerTest"))

        listOf("[]", "{}", """{"findings":{}}""").forEach { evidence ->
            assertEquals(
                OutboxDelivery.PermanentFailure("Stored inventory alert is invalid"),
                handler.deliver(alertEvent(evidence)),
            )
        }

        verify(service, never()).createAlert(any())
    }

    private fun alertEvent(evidence: String = """{"findings":[]}"""): OutboxEvent {
        val eventId = UUID.randomUUID()
        return OutboxEvent(
            id = eventId,
            eventType = "inventory.invalid_item",
            payload = """
                {
                  "event_id":"$eventId",
                  "type":"inventory.invalid_item",
                  "detector":"watchdog.invalid_item",
                  "severity":"high",
                  "evidence":$evidence
                }
            """.trimIndent(),
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
    }

    private fun connectionAlertEvent(): OutboxEvent {
        val eventId = UUID.randomUUID()
        return OutboxEvent(
            id = eventId,
            eventType = "player.connection_flagged",
            payload = """
                {
                  "event_id":"$eventId",
                  "type":"player.connection_flagged",
                  "detector":"watchdog.connection_flagged",
                  "severity":"high",
                  "evidence":{"connection_flagged":true,"findings":[]}
                }
            """.trimIndent(),
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
    }
}
