package com.projectcitybuild.pcbridge.features.bans.domain.services

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.UuidBanHttpService
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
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

    private val id = UUID.randomUUID()

    private fun event(payload: String) = OutboxEvent(
        id = id,
        eventType = "ban.create",
        payload = payload,
        payloadVersion = 1,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
    )
}
