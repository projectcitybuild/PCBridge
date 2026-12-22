package com.projectcitybuild.pcbridge.features.stats.domain

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.StatsHttpService
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger

class StatsOutboxHandlerTest {
    private val service = mock<StatsHttpService>()
    private val handler = StatsOutboxHandler(
        service,
        Logger.getLogger("StatsOutboxHandlerTest").apply { useParentHandlers = false },
    )

    @Test
    fun `sends the stored payload to the endpoint for its event type`() = runTest {
        val stats = event("minecraft.player_stats")
        val kill = event("minecraft.player_kill")
        val worldTime = event("minecraft.player_world_time")

        listOf(stats, kill, worldTime).forEach { event ->
            assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        }

        verify(service).incrementStats(Gson().fromJson(stats.payload, StoreMinecraftStatsRequest::class.java))
        verify(service).recordPlayerKill(Gson().fromJson(kill.payload, MinecraftPlayerKillStoreRequest::class.java))
        verify(service).incrementWorldTimes(Gson().fromJson(worldTime.payload, StoreMinecraftPlayerWorldTimesRequest::class.java))
        verifyNoMoreInteractions(service)
    }

    @Test
    fun `only temporary API failures are retried`() = runTest {
        mapOf(
            IOException("offline") to OutboxDelivery.Retryable::class.java,
            httpFailure(429) to OutboxDelivery.Retryable::class.java,
            httpFailure(503) to OutboxDelivery.Retryable::class.java,
            httpFailure(400) to OutboxDelivery.PermanentFailure::class.java,
        ).forEach { (failure, expected) ->
            whenever(service.incrementStats(any())).thenAnswer { throw failure }

            assertInstanceOf(expected, handler.deliver(event("minecraft.player_stats")), failure.toString())
        }
    }

    @Test
    fun `rejects events whose persisted envelope identity does not match`() = runTest {
        val invalid = event("minecraft.player_stats").let { original ->
            original.copy(payload = original.payload.replace(original.id.toString(), UUID.randomUUID().toString()))
        }

        assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(invalid))
        verifyNoInteractions(service)
    }

    @Test
    fun `rejects events whose persisted payload has an incorrect format`() = runTest {
        val invalid = event("minecraft.player_stats").let { original ->
            original.copy(payload = original.payload.replace("\"payload\":{}", "\"payload\":{\"players\":\"text\"}"))
        }

        assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(invalid))
        verifyNoInteractions(service)
    }

    private fun httpFailure(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    private fun event(eventType: String): OutboxEvent {
        val eventId = UUID.randomUUID()
        val envelope = JsonObject().apply {
            addProperty("event_id", eventId.toString())
            addProperty("event_type", eventType)
            add("payload", JsonObject())
        }
        return OutboxEvent(
            id = eventId,
            eventType = eventType,
            payload = envelope.toString(),
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
    }
}
