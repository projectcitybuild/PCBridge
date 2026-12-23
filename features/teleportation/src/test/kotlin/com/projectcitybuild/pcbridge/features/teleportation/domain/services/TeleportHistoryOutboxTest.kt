package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequest
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class TeleportHistoryOutboxTest {
    // A location has only a weak reference to its world
    private val survival = world("123e4567-e89b-12d3-a456-426614174000", "survival")
    private val creative = world("7b1f3c9e-2a4d-4e8f-9c0b-1d2e3f4a5b6c", "creative")

    @Test
    fun `sends both locations of a recorded teleport to PCB`() = runTest {
        val event = recordedEvent()
        var sent: MinecraftPlayerTeleportIngestStoreRequest? = null
        val handler = TeleportHistoryOutboxHandler(send = { sent = it })

        assertEquals(OutboxDelivery.Delivered, handler.deliver(event))

        assertEquals(
            JsonParser.parseString(
                """
                {
                    "teleports": [{
                        "id": "${event.id}",
                        "player_uuid": "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                        "from": {
                            "world_uuid": "123e4567-e89b-12d3-a456-426614174000", "world_name": "survival",
                            "x": 10.5, "y": 64.0, "z": -20.25, "pitch": 30.0, "yaw": -90.0
                        },
                        "to": {
                            "world_uuid": "7b1f3c9e-2a4d-4e8f-9c0b-1d2e3f4a5b6c", "world_name": "creative",
                            "x": 300.0, "y": 70.0, "z": 12.0, "pitch": 0.0, "yaw": 180.0
                        },
                        "teleported_at": "2026-12-02T16:30:00.123Z"
                    }]
                }
                """.trimIndent(),
            ),
            Gson().toJsonTree(sent),
        )
    }

    @Test
    fun `only temporary API failures are retried`() = runTest {
        val event = recordedEvent()
        mapOf(
            IOException("offline") to OutboxDelivery.Retryable::class.java,
            httpFailure(429) to OutboxDelivery.Retryable::class.java,
            httpFailure(503) to OutboxDelivery.Retryable::class.java,
            httpFailure(401) to OutboxDelivery.PermanentFailure::class.java,
            ResponseParserError.Validation("Unknown player") to OutboxDelivery.PermanentFailure::class.java,
        ).forEach { (failure, expected) ->
            val handler = TeleportHistoryOutboxHandler(send = { throw failure })

            assertInstanceOf(expected, handler.deliver(event), failure.toString())
        }
    }

    @Test
    fun `does not send a stored event that is not valid`() = runTest {
        var sent = false
        val handler = TeleportHistoryOutboxHandler(send = { sent = true })

        listOf("not json", "{}", """{"id": "${UUID.randomUUID()}"}""").forEach { payload ->
            val event = recordedEvent().copy(payload = payload)
            assertInstanceOf(OutboxDelivery.PermanentFailure::class.java, handler.deliver(event), payload)
        }
        assertFalse(sent)
    }

    private suspend fun recordedEvent(): OutboxEvent {
        val outbox = mock<ReliableEventOutbox>()
        val player = mock<Player>().also {
            whenever(it.uniqueId).thenReturn(UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09"))
        }

        TeleportHistoryOutbox(
            outbox = outbox,
            clock = Clock.fixed(Instant.parse("2026-12-02T16:30:00.123Z"), ZoneOffset.UTC),
        ).record(
            player = player,
            from = Location(survival, 10.5, 64.0, -20.25, -90f, 30f),
            to = Location(creative, 300.0, 70.0, 12.0, 180f, 0f),
        )

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        return event.firstValue
    }

    private fun world(
        id: String,
        name: String,
    ) = mock<World>().also {
        whenever(it.uid).thenReturn(UUID.fromString(id))
        whenever(it.name).thenReturn(name)
    }

    private fun httpFailure(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))
}
