package com.projectcitybuild.pcbridge.platform.webserver

import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WebhookRouteTest {
    private val path = "events/test"
    private val received = mutableListOf<WebhookEvent>()

    private fun respondsWith(
        expected: HttpStatusCode,
        body: String,
        contentType: ContentType = ContentType.Application.Json,
    ) = testEnvironment(listOf(FakeRoute(path)), { received.add(it) }) { env ->
        val response = client.post(path) {
            bearerAuth(env.validToken)
            contentType(contentType)
            setBody(body)
        }
        assertEquals(expected, response.status, "body: $body")
    }

    @Test
    fun `gives the event of the route to the delegate`() {
        respondsWith(HttpStatusCode.OK, """{"name": "event"}""")

        assertEquals(listOf(FakeEvent("event")), received)
    }

    @Test
    fun `a body that the route cannot read gets a 400`() {
        listOf("", "null", "{}", "[]", "text", """{"unexpected"}""").forEach { body ->
            respondsWith(HttpStatusCode.BadRequest, body)
        }
        respondsWith(HttpStatusCode.BadRequest, """{"name": "event"}""", ContentType.Text.Plain)

        assertEquals(emptyList<WebhookEvent>(), received)
    }
}
