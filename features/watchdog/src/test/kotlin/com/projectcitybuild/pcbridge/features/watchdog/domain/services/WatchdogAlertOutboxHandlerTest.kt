package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreSecurityAlertRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerAlertHttpService
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger

class WatchdogAlertOutboxHandlerTest {
    private val service = mock<ServerAlertHttpService>()
    private val handler = WatchdogAlertOutboxHandler(
        service,
        Logger.getLogger("WatchdogAlertOutboxHandlerTest").apply { useParentHandlers = false },
    )

    @Test
    fun `sends the stored payload for inventory and flagged connection alerts`() = runTest {
        listOf(inventoryAlert(), connectionAlert()).forEach { event ->
            assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
            verify(service).createAlert(Gson().fromJson(event.payload, StoreSecurityAlertRequest::class.java))
        }
    }

    @Test
    fun `only temporary API failures are retried`() = runTest {
        mapOf(
            IOException("offline") to OutboxDelivery.Retryable::class.java,
            httpFailure(408) to OutboxDelivery.Retryable::class.java,
            httpFailure(429) to OutboxDelivery.Retryable::class.java,
            httpFailure(503) to OutboxDelivery.Retryable::class.java,
            httpFailure(409) to OutboxDelivery.PermanentFailure::class.java,
            httpFailure(422) to OutboxDelivery.PermanentFailure::class.java,
        ).forEach { (failure, expected) ->
            whenever(service.createAlert(any())).thenAnswer { throw failure }

            assertInstanceOf(expected, handler.deliver(inventoryAlert()), failure.toString())
        }
    }

    @Test
    fun `invalid stored alerts are permanent failures and are not sent`() = runTest {
        listOf(
            inventoryAlert().copy(payload = "not json"),
            inventoryAlert().copy(payload = inventoryAlert().payload),
            inventoryAlert().copy(eventType = "player.connection_flagged"),
            inventoryAlert(evidence = "[]"),
            inventoryAlert(evidence = "{}"),
            inventoryAlert(evidence = """{"findings":{}}"""),
            inventoryAlert(evidence = """{"findings":["not a finding"]}"""),
        ).forEach { event ->
            assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event), event.payload)
        }
        verifyNoInteractions(service)
    }

    private fun httpFailure(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    private fun inventoryAlert(evidence: String = """{"findings":[]}""") =
        alert("inventory.invalid_item", "watchdog.invalid_item", evidence)

    private fun connectionAlert() = alert(
        type = "player.connection_flagged",
        detector = "watchdog.connection_flagged",
        evidence = """{"connection_flagged":true,"findings":[]}""",
    )

    private fun alert(
        type: String,
        detector: String,
        evidence: String,
    ): OutboxEvent {
        val eventId = UUID.randomUUID()
        return OutboxEvent(
            id = eventId,
            eventType = type,
            payload = """
                {
                  "event_id":"$eventId",
                  "type":"$type",
                  "detector":"$detector",
                  "severity":"high",
                  "evidence":$evidence
                }
            """.trimIndent(),
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
    }
}
