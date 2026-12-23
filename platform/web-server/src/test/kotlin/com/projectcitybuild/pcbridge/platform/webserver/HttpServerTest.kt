package com.projectcitybuild.pcbridge.platform.webserver

import com.projectcitybuild.pcbridge.platform.webserver.data.HttpServerConfig
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.ConnectException
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CopyOnWriteArrayList

class HttpServerTest {
    private val port = ServerSocket(0).use { it.localPort }
    private val received = CopyOnWriteArrayList<WebhookEvent>()

    private fun server(
        authToken: String,
        webhookRoutes: List<WebhookRoute> = listOf(FakeRoute("events/test")),
        webhookDelegate: WebhookDelegate = WebhookDelegate { received.add(it) },
    ) = HttpServer(
        config = HttpServerConfig(host = "127.0.0.1", port = port, authToken = authToken),
        webhookRoutes = webhookRoutes,
        webhookDelegate = webhookDelegate,
    )

    private fun post(): Int = HttpClient.newHttpClient().use { client ->
        client
            .send(
                HttpRequest
                    .newBuilder(URI("http://127.0.0.1:$port/events/test"))
                    .header("Authorization", "Bearer secret")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("""{"name": "event"}"""))
                    .build(),
                HttpResponse.BodyHandlers.discarding(),
            ).statusCode()
    }

    @Test
    fun `does not start without a secret token`() = runBlocking {
        listOf("REPLACE_WITH_A_RANDOM_SECRET", "", "  ").forEach { token ->
            val server = server(authToken = token)
            try {
                val failure = assertThrows<IllegalArgumentException>("token: '$token'") { server.start() }
                assertTrue("web_server.token" in failure.message.orEmpty())
            } finally {
                server.stop()
            }
        }
    }

    @Test
    fun `refuses two webhooks with the same path`() {
        val failure = assertThrows<IllegalArgumentException> {
            server(authToken = "secret", webhookRoutes = listOf(FakeRoute("events/a"), FakeRoute("events/a")))
        }

        assertTrue("events/a" in failure.message.orEmpty())
    }

    @Test
    fun `accepts webhooks only while ready and releases its port for the next engine`() = runBlocking {
        val old = server(authToken = "secret")
        val next = server(authToken = "secret")
        try {
            old.start()
            assertNotEquals(200, post())
            assertEquals(0, received.size)

            old.acceptIngress()
            assertEquals(200, post())
            assertEquals(1, received.size)

            old.stop()
            assertThrows<ConnectException> { post() }

            next.start()
            next.acceptIngress()
            assertEquals(200, post())
            assertEquals(2, received.size)
        } finally {
            old.stop()
            next.stop()
        }
    }

    /**
     * The hot reload stops the server from the server thread. PCB sends an event
     * again if it gets no success response.
     */
    @Test
    fun `a webhook in progress that needs the stopping thread completes`() = runBlocking {
        val stoppingThread = coroutineContext
        val eventStarted = CompletableDeferred<Unit>()
        val stopStarted = CompletableDeferred<Unit>()
        val server = server(
            authToken = "secret",
            webhookDelegate = {
                eventStarted.complete(Unit)
                stopStarted.await()
                withContext(stoppingThread) { received.add(it) }
            },
        )
        server.start()
        server.acceptIngress()
        val response = async(Dispatchers.IO) { post() }
        eventStarted.await()

        stopStarted.complete(Unit)
        server.stop()

        assertEquals(1, received.size)
        assertEquals(200, response.await())
    }
}
