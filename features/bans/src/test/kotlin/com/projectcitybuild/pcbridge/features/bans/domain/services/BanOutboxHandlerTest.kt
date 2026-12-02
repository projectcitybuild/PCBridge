package com.projectcitybuild.pcbridge.features.bans.domain.services

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.UuidBanHttpService
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger

class BanOutboxHandlerTest {
    private val api = mock<UuidBanHttpService>()
    private val banStore = mock<LocalBanStore>()
    private val handler = BanOutboxHandler(api, banStore, Logger.getLogger("BanOutboxHandlerTest"))

    @Test
    fun `invalid stored envelope is a permanent failure`() = runTest {
        val result = handler.deliver(event(payload = "[]"))

        assertEquals(
            OutboxDelivery.PermanentFailure("Stored ban event payload must be a JSON object"),
            result,
        )
        verify(api, never()).createEvent(any())
    }

    @Test
    fun `invalid expiry is a permanent failure`() = runTest {
        val event = event(
            payload = """{"event_id":"$id","event_type":"ban.create","payload":{"expires_at":"not-a-time"}}""",
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Stored ban expiry is not a valid ISO-8601 timestamp"),
            handler.deliver(event),
        )
        verify(api, never()).createEvent(any())
    }

    @Test
    fun `versioned unban is delivered and confirmed by matching response version`() = runTest {
        val event = event(
            eventType = "ban.unban",
            payload = """{"event_id":"$id","event_type":"ban.unban","payload":{"banned_uuid":"$playerUuid","state_version":2}}""",
        )
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"applied","state_version":2}"""),
        )

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        verify(banStore).removeAfterRemoteConfirmation(event.id)
    }

    @Test
    fun `superseded ban is delivered after reconciling authoritative state`() = runTest {
        val event = versionedEvent(version = 1)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"stale","state_version":2,"is_banned":false}"""),
        )

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        verify(banStore).reconcileStaleState(eq(event.id), eq(1L), eq(false), any())
        verify(banStore, never()).removeAfterRemoteConfirmation(any())
    }

    @Test
    fun `superseded unban is delivered after reconciling authoritative state`() = runTest {
        val event = versionedEvent(eventType = "ban.unban", version = 2)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"stale","state_version":3,"is_banned":false}"""),
        )

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))
        verify(banStore).reconcileStaleState(eq(event.id), eq(2L), eq(false), any())
        verify(banStore, never()).removeAfterRemoteConfirmation(any())
    }

    @Test
    fun `accepted response with mismatched version is permanently rejected`() = runTest {
        val event = event(
            eventType = "ban.unban",
            payload = """{"event_id":"$id","event_type":"ban.unban","payload":{"banned_uuid":"$playerUuid","state_version":2}}""",
        )
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"accepted","state_version":1}"""),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API response did not confirm the requested state version"),
            handler.deliver(event),
        )
    }

    @Test
    fun `accepted response without a version is permanently rejected`() = runTest {
        val event = versionedEvent(version = 2)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"accepted"}"""),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API response did not confirm the requested state version"),
            handler.deliver(event),
        )
    }

    @Test
    fun `malformed response version is permanently rejected`() = runTest {
        val event = versionedEvent(version = 2)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"accepted","state_version":2.5}"""),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API response did not confirm the requested state version"),
            handler.deliver(event),
        )
    }

    @Test
    fun `non-object response is permanently rejected`() = runTest {
        val event = versionedEvent(version = 2)
        whenever(api.createEvent(any())).thenReturn(JsonParser.parseString("[]"))

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API response was not a JSON object"),
            handler.deliver(event),
        )
    }

    @Test
    fun `stale response with equal version is permanently rejected`() = runTest {
        val event = versionedEvent(version = 2)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"stale","state_version":2}"""),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API stale response did not report a newer state version"),
            handler.deliver(event),
        )
        verify(banStore, never()).removeAfterRemoteConfirmation(any())
    }

    @Test
    fun `stale response with lower version is permanently rejected`() = runTest {
        val event = versionedEvent(version = 2)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"stale","state_version":1}"""),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API stale response did not report a newer state version"),
            handler.deliver(event),
        )
        verify(banStore, never()).removeAfterRemoteConfirmation(any())
    }

    @Test
    fun `stale response without a version is permanently rejected`() = runTest {
        val event = versionedEvent(version = 2)
        whenever(api.createEvent(any())).thenReturn(
            JsonParser.parseString("""{"status":"stale"}"""),
        )

        assertEquals(
            OutboxDelivery.PermanentFailure("Ban API response did not confirm the requested state version"),
            handler.deliver(event),
        )
    }

    private val id = UUID.randomUUID()
    private val playerUuid = UUID.randomUUID()

    private fun versionedEvent(
        eventType: String = "ban.create",
        version: Long,
    ) = event(
        eventType = eventType,
        payload = """
            {"event_id":"$id","event_type":"$eventType","payload":{
                "banned_uuid":"$playerUuid","state_version":$version
            }}
        """.trimIndent(),
    )

    private fun event(
        payload: String,
        eventType: String = "ban.create",
    ) = OutboxEvent(
        id = id,
        eventType = eventType,
        payload = payload,
        payloadVersion = 1,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
    )
}
