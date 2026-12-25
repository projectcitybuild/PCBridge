package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions

class ServerEventHttpServiceTest {
    private val body = """
        {"events": [
            {"id": 1, "type": "player_changed", "key": "069a79f444e94726a5befca90e38aaf5", "mail": null},
            {"id": 2, "type": "mail_received", "key": null, "mail": {"player_uuids": ["a"], "category": "direct", "sender": "Notch"}},
            {"id": 3, "type": "type_of_a_newer_version", "key": null, "mail": null}
        ]}
    """.trimIndent()

    @Test
    fun `acknowledges events and reads the next events, also if a type is not known`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(body))
            server.start()

            val events = pcbHttp(server).serverEvents.poll(acknowledgedIds = listOf(7, 8))

            val request = server.takeRequest()
            assertEquals("POST /v3/server/events/poll", "${request.method} ${request.path}")
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
            assertEquals("""{"acknowledged_ids":[7,8]}""", request.body.readUtf8())
            assertEquals(listOf(1, 2, 3), events.map { it.id })
            assertEquals(listOf(ServerEventType.player_changed, ServerEventType.mail_received, null), events.map { it.type })
            assertEquals("069a79f444e94726a5befca90e38aaf5", events[0].key)
            assertEquals(MailCategory.direct, events[1].mail?.category)
        }
    }

    /**
     * The server sends this request thousands of times each day.
     */
    @Test
    fun `a request for events is not in the log or the traces`() = runBlocking {
        val logged = mutableListOf<Map<String, Any?>>()
        val openTelemetry = mock<OpenTelemetry>()
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(body))
            server.start()

            pcbHttp(server, logged, openTelemetry).serverEvents.poll(acknowledgedIds = emptyList())

            assertEquals(emptyList<Any>(), logged)
            verifyNoInteractions(openTelemetry)
        }
    }

    private fun pcbHttp(
        server: MockWebServer,
        logged: MutableList<Map<String, Any?>> = mutableListOf(),
        openTelemetry: OpenTelemetry = OpenTelemetry.noop(),
    ) = PCBHttp(
        authToken = "test-token",
        baseURL = server.url("/").toString(),
        logger = StructuredLoggingInterceptor { logged += it },
        openTelemetry = openTelemetry,
    )
}
