package com.projectcitybuild.pcbridge.features.stats.domain

import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.StatsHttpService
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger

class StatsOutboxHandlerTest {
    @Test
    fun `dispatches each event type to the matching API endpoint`() = runTest {
        val service = mock<StatsHttpService>()
        val handler = StatsOutboxHandler(service, Logger.getLogger("StatsOutboxHandlerTest"))

        listOf(
            event("minecraft.player_stats"),
            event("minecraft.player_kill"),
            event("minecraft.player_world_time"),
        ).forEach { event ->
            assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        }

        verify(service).incrementStatsEvent(any())
        verify(service).recordPlayerKillEvent(any())
        verify(service).incrementWorldTimesEvent(any())
    }

    @Test
    fun `rejects events whose persisted envelope identity does not match`() = runTest {
        val service = mock<StatsHttpService>()
        val handler = StatsOutboxHandler(service, Logger.getLogger("StatsOutboxHandlerTest"))
        val invalid = event("minecraft.player_stats").let { original ->
            original.copy(payload = original.payload.replace(original.id.toString(), UUID.randomUUID().toString()))
        }

        assertEquals(
            OutboxDelivery.PermanentFailure("Stored stats event is invalid"),
            handler.deliver(invalid),
        )
        verify(service, never()).incrementStatsEvent(any())
    }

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
