package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MailHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class MailHttpServiceTest {
    private val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
    private val recipientUUID = UUID.fromString("8c4a4a5e-2f6a-4d8b-9a46-0c5d3a1b2e7f")

    @Test
    fun `fetches inbox page and omits cursor for first page`() = runBlocking {
        withService { server, service ->
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                        "data": [{
                            "id": 4,
                            "category": "announcement",
                            "sender": "Staff",
                            "subject": "Event",
                            "read_at": null,
                            "received_at": "2026-12-20T10:00:00.000000Z"
                        }],
                        "next_cursor": "eyJpZCI6NH0"
                    }
                    """.trimIndent(),
                ),
            )

            val inbox = service.inbox(playerUUID, perPage = 10, cursor = null)

            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/v3/players/$playerUUID/mail?per_page=10", request.path)
            assertEquals(MailCategory.announcement, inbox.data.single().category)
            assertNull(inbox.data.single().readAt)
            assertEquals("eyJpZCI6NH0", inbox.nextCursor)
        }
    }

    @Test
    fun `passes cursor for later pages`() = runBlocking {
        withService { server, service ->
            server.enqueue(MockResponse().setBody("""{"data": [], "next_cursor": null}"""))

            service.inbox(playerUUID, perPage = 10, cursor = "eyJpZCI6NH0")

            assertEquals("/v3/players/$playerUUID/mail?per_page=10&cursor=eyJpZCI6NH0", server.takeRequest().path)
        }
    }

    @Test
    fun `fetches unread count`() = runBlocking {
        withService { server, service ->
            server.enqueue(MockResponse().setBody("""{"count": 3}"""))

            val count = service.unreadCount(playerUUID)

            assertEquals(3, count)
            assertEquals("/v3/players/$playerUUID/mail/unread-count", server.takeRequest().path)
        }
    }

    @Test
    fun `reads mail by marking it as read`() = runBlocking {
        withService { server, service ->
            server.enqueue(MockResponse().setBody(mailJson(id = 7)))

            val mail = service.read(playerUUID, mailId = 7)

            val request = server.takeRequest()
            assertEquals("PATCH", request.method)
            assertEquals("/v3/players/$playerUUID/mail/7/read", request.path)
            assertEquals("Hello there", mail.body)
        }
    }

    @Test
    fun `sends mail as json`() = runBlocking {
        withService { server, service ->
            server.enqueue(MockResponse().setResponseCode(201).setBody(mailJson(id = 8)))

            service.send(playerUUID, recipientUUID, subject = "Hi", body = "Hello there")

            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v3/players/$playerUUID/mail", request.path)
            val payload = JsonParser.parseString(request.body.readUtf8()).asJsonObject
            assertEquals(recipientUUID.toString(), payload.get("recipient_uuid").asString)
            assertEquals("Hi", payload.get("subject").asString)
            assertEquals("Hello there", payload.get("body").asString)
        }
    }

    private fun mailJson(id: Int) = """
        {
            "id": $id,
            "category": "direct",
            "sender": "Notch",
            "subject": "Hi",
            "body": "Hello there",
            "read_at": "2026-12-20T10:05:00.000000Z",
            "received_at": "2026-12-20T10:00:00.000000Z"
        }
        """.trimIndent()

    private suspend fun withService(block: suspend (MockWebServer, MailHttpService) -> Unit) {
        MockWebServer().use { server ->
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            block(server, MailHttpService(retrofit, ResponseParser()))
        }
    }
}
