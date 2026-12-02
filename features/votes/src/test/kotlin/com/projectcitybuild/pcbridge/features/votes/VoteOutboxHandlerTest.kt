package com.projectcitybuild.pcbridge.features.votes

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteRecordResult
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteOutboxHandler
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger
import kotlin.coroutines.EmptyCoroutineContext

class VoteOutboxHandlerTest {
    @Test
    fun `resolves player UUID and sends the stable event envelope`() = runTest {
        val event = voteEvent()
        val voteService = mock<VoteHttpService>()
        val playerLookup = mock<PlayerLookup>()
        val playerUuid = UUID.randomUUID()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(playerUuid)
        whenever(voteService.recordEvent(any())).thenReturn(VoteRecordResult.ALREADY_RECORDED)
        val handler = VoteOutboxHandler(
            voteHttpService = voteService,
            playerLookup = playerLookup,
            server = mock<Server>(),
            minecraftDispatcher = { EmptyCoroutineContext },
            logger = Logger.getLogger("VoteOutboxHandlerTest"),
        )

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))

        val request = argumentCaptor<String>()
        verify(voteService).recordEvent(request.capture())
        val envelope = JsonParser.parseString(request.firstValue).asJsonObject
        assertEquals(event.id.toString(), envelope.get("event_id").asString)
        assertEquals("minecraft.vote", envelope.get("event_type").asString)
        assertEquals(playerUuid.toString(), envelope.getAsJsonObject("payload").get("player_uuid").asString)
        assertEquals(1735689600123, envelope.getAsJsonObject("payload").get("timestamp").asLong)
    }

    @Test
    fun `rejects malformed stored vote events`() = runTest {
        val voteService = mock<VoteHttpService>()
        val handler = VoteOutboxHandler(
            voteHttpService = voteService,
            playerLookup = mock(),
            server = mock<Server>(),
            minecraftDispatcher = { EmptyCoroutineContext },
            logger = Logger.getLogger("VoteOutboxHandlerTest"),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Stored vote event is invalid"),
            handler.deliver(voteEvent().copy(payload = "{}")),
        )
        verify(voteService, never()).recordEvent(any())
    }

    private fun voteEvent(): OutboxEvent {
        val eventId = UUID.randomUUID()
        val payload = JsonObject().apply {
            addProperty("username", "ExamplePlayer")
            addProperty("service_name", "ExampleVoteSite")
            addProperty("address", "203.0.113.10")
            addProperty("timestamp", 1735689600123)
            add("additional_data", com.google.gson.JsonNull.INSTANCE)
        }
        val envelope = JsonObject().apply {
            addProperty("event_id", eventId.toString())
            addProperty("event_type", "minecraft.vote")
            add("payload", payload)
        }
        return OutboxEvent(
            id = eventId,
            eventType = "minecraft.vote",
            payload = envelope.toString(),
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
    }
}
