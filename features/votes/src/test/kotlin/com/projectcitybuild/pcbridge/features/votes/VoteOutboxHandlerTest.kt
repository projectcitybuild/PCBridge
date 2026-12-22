package com.projectcitybuild.pcbridge.features.votes

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequestPayload
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteRecordResult
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteOutboxHandler
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger
import kotlin.coroutines.EmptyCoroutineContext

class VoteOutboxHandlerTest {
    private val voteService = mock<VoteHttpService>()
    private val playerLookup = mock<PlayerLookup>()
    private val server = mock<Server>()
    private val playerUuid = UUID.randomUUID()
    private val handler = VoteOutboxHandler(
        voteHttpService = voteService,
        playerLookup = playerLookup,
        server = server,
        minecraftDispatcher = { EmptyCoroutineContext },
        logger = Logger.getLogger("VoteOutboxHandlerTest").apply { useParentHandlers = false },
    )

    @BeforeEach
    fun setUp() = runBlocking<Unit> {
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(playerUuid)
    }

    @Test
    fun `resolves player UUID and sends the stable event envelope`() = runTest {
        val event = voteEvent()
        whenever(voteService.record(any())).thenReturn(VoteRecordResult.CREATED)

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))

        val request = argumentCaptor<MinecraftVoteStoreRequest>()
        verify(voteService).record(request.capture())
        assertEquals(
            MinecraftVoteStoreRequest(
                eventId = event.id,
                eventType = MinecraftVoteStoreRequest.EventType.minecraftPeriodVote,
                payload = MinecraftVoteStoreRequestPayload(
                    playerUuid = playerUuid,
                    serviceName = "ExampleVoteSite",
                    address = "203.0.113.10",
                    timestamp = 1735689600123,
                    username = "ExamplePlayer",
                ),
            ),
            request.firstValue,
        )
    }

    @Test
    fun `vote is announced only the first time that it is recorded`() = runTest {
        whenever(voteService.record(any()))
            .thenReturn(VoteRecordResult.CREATED, VoteRecordResult.ALREADY_RECORDED)

        repeat(2) { assertEquals(OutboxDelivery.Delivered, handler.deliver(voteEvent())) }

        verify(server).broadcast(any<Component>())
    }

    @Test
    fun `failed announcement does not cause a recorded vote to be sent again`() = runTest {
        whenever(voteService.record(any())).thenReturn(VoteRecordResult.CREATED)
        whenever(server.broadcast(any<Component>())).thenThrow(IllegalStateException("server is stopping"))

        assertEquals(OutboxDelivery.Delivered, handler.deliver(voteEvent()))
    }

    @Test
    fun `temporary player lookup and API failures are retried`() = runTest {
        whenever(voteService.record(any())).thenAnswer { throw IOException("offline") }
        assertInstanceOf(OutboxDelivery.Retryable::class.java, handler.deliver(voteEvent()))

        whenever(playerLookup.findUuid(any())).thenAnswer { throw IOException("offline") }
        assertInstanceOf(OutboxDelivery.Retryable::class.java, handler.deliver(voteEvent()))
    }

    @Test
    fun `malformed events and unknown players are rejected without an API request`() = runTest {
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(null)

        listOf(voteEvent(), voteEvent().copy(payload = "{}")).forEach { event ->
            assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event))
        }
        verifyNoInteractions(voteService)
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
