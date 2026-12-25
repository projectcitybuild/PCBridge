package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.domain.services

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.util.UUID

class LoadoutOutboxHandlerTest {
    private val player = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
    private val changedAt = Instant.parse("2026-05-10T11:00:00.123Z")
    private val recorded = mutableListOf<Pair<UUID, Instant>>()
    private var failure: Exception? = null
    private val handler = LoadoutOutboxHandler(
        send = { _, _, _ -> failure?.let { throw it } },
        onRecorded = { uuid, time -> recorded.add(uuid to time) },
    )

    // Events stay in the database across versions. Do not change this format.
    private val event = event("""{"playerUUID":"$player","cosmeticIds":["trail.flame"],"changedAt":"$changedAt"}""")

    private fun event(payload: String) = OutboxEvent(
        id = UUID.randomUUID(),
        eventType = "player.loadout",
        payload = payload,
        payloadVersion = 1,
        createdAt = changedAt,
    )

    @Test
    fun `an outage of PCB makes a retry, and the change stays unsent`() = runTest {
        listOf(IOException("offline"), httpError(503), httpError(429)).forEach {
            failure = it
            assertInstanceOf(OutboxDelivery.Retryable::class.java, handler.deliver(event))
        }
        assertEquals(emptyList<Any>(), recorded)
    }

    @Test
    fun `a loadout that PCB refuses is not sent again, and does not stay in the memory`() = runTest {
        failure = httpError(404)
        val delivery = assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event))

        handler.onPermanentFailure(event, delivery.error)

        assertEquals(listOf(player to changedAt), recorded)
    }

    @Test
    fun `an event that cannot be read is not sent again`() = runTest {
        listOf(
            "not json",
            """{"playerUUID":"wrong","cosmeticIds":[],"changedAt":"$changedAt"}""",
            """{"playerUUID":"$player","cosmeticIds":[],"changedAt":"yesterday"}""",
        ).forEach { payload ->
            assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event(payload)))
        }
    }

    private fun httpError(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody()))
}
