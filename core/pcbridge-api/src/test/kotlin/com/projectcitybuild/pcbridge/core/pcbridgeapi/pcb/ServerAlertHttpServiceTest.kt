package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerAlertHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import retrofit2.HttpException

class ServerAlertHttpServiceTest {
    @Test
    fun `posts the alert payload to the server alerts endpoint`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = ServerAlertHttpService(retrofit)
            val payload = """{"event_id":"id-1","type":"inventory.invalid_item"}"""

            service.createAlert(payload)

            val request = server.takeRequest()
            assertEquals("/v3/server/alerts", request.path)
            assertEquals("POST", request.method)
            assertEquals(payload, request.body.readUtf8())
        }
    }

    @Test
    fun `does not convert a conflict acknowledgement into success`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(409)
                    .setBody("""{"message":"duplicate"}"""),
            )
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = ServerAlertHttpService(retrofit)

            val failure = assertThrows<HttpException> {
                runBlocking { service.createAlert("""{"event_id":"id-1"}""") }
            }
            assertEquals(409, failure.code())
        }
    }
}
