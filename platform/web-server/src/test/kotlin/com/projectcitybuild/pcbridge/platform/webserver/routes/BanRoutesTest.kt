package com.projectcitybuild.pcbridge.platform.webserver.routes

import com.projectcitybuild.pcbridge.platform.webserver.WebhookDelegate
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.testEnvironment
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class BanRoutesTest {
    private val received = mutableListOf<WebhookEvent>()
    private val webhookDelegate = WebhookDelegate { received.add(it) }

    @Test
    fun `player ban is forwarded with its player, reason and expiry`() = testEnvironment(webhookDelegate) { env ->
        val response = client.post("events/ban/uuid") {
            bearerAuth(env.validToken)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {
                    "id": 1,
                    "banned_player": {"player_id": 2, "uuid": "069a79f444e94726a5befca90e38aaf5"},
                    "reason": "griefing",
                    "created_at": "2026-11-28T00:00:00.000000Z",
                    "updated_at": "2026-11-28T00:00:00.000000Z",
                    "expires_at": "2026-12-28T12:30:00.000000Z"
                }
                """.trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val ban = (received.single() as WebhookEvent.UUIDBanRequested).ban
        assertEquals("069a79f444e94726a5befca90e38aaf5", ban.bannedPlayer?.uuid)
        assertEquals("griefing", ban.reason)
        assertEquals(LocalDateTime.parse("2026-12-28T12:30:00"), ban.expiresAt)
    }

    @Test
    fun `IP ban is forwarded with its address and reason`() = testEnvironment(webhookDelegate) { env ->
        val response = client.post("events/ban/ip") {
            bearerAuth(env.validToken)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {
                    "id": 1,
                    "ip_address": "192.0.2.1",
                    "banner_player_id": 2,
                    "reason": "griefing",
                    "created_at": "2026-11-28T00:00:00.000000Z",
                    "updated_at": "2026-11-28T00:00:00.000000Z"
                }
                """.trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val ban = (received.single() as WebhookEvent.IPBanRequested).ban
        assertEquals("192.0.2.1", ban.ipAddress)
        assertEquals("griefing", ban.reason)
    }
}
