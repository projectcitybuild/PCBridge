package com.projectcitybuild.pcbridge.platform.webserver.routes

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.util.UUID

class MailRoutesTest {
    private val route = "events/mail/received"

    private lateinit var webhookDelegate: WebhookDelegate

    @BeforeEach
    fun setUp() {
        webhookDelegate = mock(WebhookDelegate::class.java)
    }

    @Test
    fun `calls webhook delegate with the players that received mail`() = testEnvironment(webhookDelegate) { env ->
        val response = client.post(route) {
            bearerAuth(env.validToken)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {
                    "player_uuids": ["069a79f444e94726a5befca90e38aaf5", "853c80ef-3c37-49fd-aa49-938b674adae6"],
                    "category": "announcement",
                    "sender": "Staff"
                }
                """.trimIndent(),
            )
        }
        assertEquals(HttpStatusCode.OK, response.status)

        verify(webhookDelegate).handle(
            WebhookEvent.PlayerMailReceived(
                playerUUIDs = listOf(
                    UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"),
                    UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6"),
                ),
                category = MailCategory.announcement,
                senderName = "Staff",
            ),
        )
    }

    @Test
    fun `incomplete or unknown fields return 400`() = testEnvironment(webhookDelegate) { env ->
        val player = "069a79f444e94726a5befca90e38aaf5"
        listOf(
            """{"category": "direct", "sender": "Notch"}""",
            """{"player_uuids": [], "category": "direct", "sender": "Notch"}""",
            """{"player_uuids": ["$player"], "sender": "Notch"}""",
            """{"player_uuids": ["$player"], "category": "unknown", "sender": "Notch"}""",
            """{"player_uuids": ["$player"], "category": "direct"}""",
        ).forEach { body ->
            val response = client.post(route) {
                bearerAuth(env.validToken)
                contentType(ContentType.Application.Json)
                setBody(body)
            }

            assertEquals(HttpStatusCode.BadRequest, response.status, body)
        }
        verify(webhookDelegate, never()).handle(any())
    }

    @Test
    fun `invalid uuid returns 400`() = testEnvironment(webhookDelegate) { env ->
        val response = client.post(route) {
            bearerAuth(env.validToken)
            contentType(ContentType.Application.Json)
            setBody("""{"player_uuids": ["invalid"], "category": "direct", "sender": "Notch"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        verify(webhookDelegate, never()).handle(any())
    }
}
