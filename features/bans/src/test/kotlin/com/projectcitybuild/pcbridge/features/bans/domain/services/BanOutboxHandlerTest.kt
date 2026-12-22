package com.projectcitybuild.pcbridge.features.bans.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStore200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.UuidBanHttpService
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import kotlinx.coroutines.test.runTest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.logging.Logger
import kotlin.time.Duration.Companion.seconds

class BanOutboxHandlerTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val id = UUID.randomUUID()
    private val playerUuid = UUID.randomUUID()
    private val api = mock<UuidBanHttpService>()
    private val banStore = mock<LocalBanStore>()
    private val handler = BanOutboxHandler(
        api,
        banStore,
        Logger.getLogger("BanOutboxHandlerTest").apply { useParentHandlers = false },
        Clock.fixed(now, ZoneOffset.UTC),
    )

    @Test
    fun `invalid stored events are permanent failures and are not sent`() = runTest {
        listOf(
            "not json",
            "[]",
            """{"event_id":"${UUID.randomUUID()}","event_type":"ban.create","payload":{}}""",
            """{"event_id":"$id","event_type":"ban.unban","payload":{"state_version":2}}""",
            """{"event_id":"$id","event_type":"ban.create"}""",
            """{"event_id":"$id","event_type":"ban.create","payload":{"state_version":-1}}""",
            """{"event_id":"$id","event_type":"ban.create","payload":{"expires_at":"not-a-time"}}""",
        ).forEach { payload ->
            assertPermanentFailure(handler.deliver(event(payload)), payload)
        }
        verifyNoInteractions(api)
    }

    @Test
    fun `ban that expired while it was queued is not sent`() = runTest {
        val expired = event(
            """{"event_id":"$id","event_type":"ban.create","payload":{"state_version":2,"expires_at":"$now"}}""",
        )

        assertPermanentFailure(handler.deliver(expired))
        verifyNoInteractions(api)
    }

    @Test
    fun `ban and unban are confirmed when the response has the same version`() = runTest {
        listOf("ban.create", "ban.unban").forEach { eventType ->
            listOf("accepted", "applied", "duplicate").forEach { status ->
                val event = versionedEvent(version = 2, eventType = eventType)
                apiReturns("""{"status":"$status","state_version":2}""")

                assertEquals(OutboxDelivery.Delivered, handler.deliver(event), "$eventType $status")
            }
        }
        verify(banStore, times(6)).removeAfterRemoteConfirmation(id)
    }

    @Test
    fun `superseded event applies the newer remote ban state`() = runTest {
        listOf(true, false).forEach { isBanned ->
            apiReturns("""{"status":"stale","state_version":3,"is_banned":$isBanned}""")

            assertEquals(OutboxDelivery.Delivered, handler.deliver(versionedEvent(version = 2)))

            verify(banStore).reconcileStaleState(id, 2, isBanned, now)
        }
    }

    @Test
    fun `response that does not confirm the event is a permanent failure and does not change the local ban`() = runTest {
        listOf(
            "[]",
            """{"state_version":2}""",
            """{"status":"accepted"}""",
            """{"status":"accepted","state_version":1}""",
            """{"status":"accepted","state_version":2.5}""",
            """{"status":"unknown","state_version":2}""",
            """{"status":"stale"}""",
            """{"status":"stale","state_version":1,"is_banned":false}""",
            """{"status":"stale","state_version":2,"is_banned":false}""",
            """{"status":"stale","state_version":3}""",
        ).forEach { response ->
            apiReturns(response)
            assertPermanentFailure(handler.deliver(versionedEvent(version = 2)), response)
        }
        verifyNoInteractions(banStore)
    }

    @Test
    fun `temporary API failures are retried and do not change the local ban`() = runTest {
        listOf(
            IOException("offline"),
            httpFailure(408),
            httpFailure(429),
            httpFailure(503),
        ).forEach { failure ->
            whenever(api.createEvent(any())).thenAnswer { throw failure }

            val result = handler.deliver(versionedEvent(version = 2))

            assertInstanceOf(OutboxDelivery.Retryable::class.java, result, failure.toString())
        }
        verifyNoInteractions(banStore)
    }

    @Test
    fun `retry waits for the time that the API requests`() = runTest {
        mapOf(
            "120" to 120.seconds,
            "Thu, 01 Jan 2026 00:01:00 GMT" to 60.seconds,
            "Wed, 31 Dec 2025 23:59:00 GMT" to 0.seconds,
            "invalid" to null,
        ).forEach { (header, expected) ->
            whenever(api.createEvent(any())).thenAnswer { throw httpFailure(429, retryAfter = header) }

            val result = handler.deliver(versionedEvent(version = 2)) as OutboxDelivery.Retryable

            assertEquals(expected, result.retryAfter, header)
        }
    }

    @Test
    fun `rejected request is a permanent failure`() = runTest {
        whenever(api.createEvent(any())).thenAnswer { throw httpFailure(422) }

        assertPermanentFailure(handler.deliver(versionedEvent(version = 2)))
    }

    @Test
    fun `permanent failure marks the local ban, also when the payload is not readable`() = runTest {
        handler.onPermanentFailure(event("not json"), "rejected")

        verify(banStore).markSyncFailed(id, "rejected")
    }

    private suspend fun apiReturns(response: String) {
        whenever(api.createEvent(any())).thenAnswer {
            // Retrofit reads the response in the same way, and also throws for an incorrect format.
            Gson().fromJson(response, PlayerBanStore200Response::class.java)
        }
    }

    private fun assertPermanentFailure(
        result: OutboxDelivery,
        message: String? = null,
    ) {
        assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, result, message)
    }

    private fun httpFailure(
        code: Int,
        retryAfter: String? = null,
    ): HttpException {
        val raw = okhttp3.Response
            .Builder()
            .code(code)
            .message("")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("http://localhost").build())
            .apply { retryAfter?.let { header("Retry-After", it) } }
            .build()
        return HttpException(Response.error<Any>("".toResponseBody(), raw))
    }

    private fun versionedEvent(
        version: Long,
        eventType: String = "ban.create",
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
        createdAt = now,
    )
}
