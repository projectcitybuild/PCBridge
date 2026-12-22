package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionStartRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftOnlinePlayersRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import retrofit2.Retrofit

class ConnectionPresenceSerializationTest {
    @Test
    fun `sends the joined player as JSON`() = withServer { server, retrofit ->
        retrofit.pcb().connectionStart(ServerMinecraftConnectionStartRequest(uuid = "123e4567-e89b-12d3-a456-426614174000"))

        val request = server.takeRequest()
        assertEquals("/v3/server/connection/start", request.path)
        assertEquals("POST", request.method)
        assertEquals("""{"uuid":"123e4567-e89b-12d3-a456-426614174000"}""", request.body.readUtf8())
    }

    @Test
    fun `sends online players as a JSON list, also when nobody is online`() = withServer { server, retrofit ->
        retrofit.pcb().reportOnlinePlayers(ServerMinecraftOnlinePlayersRequest(uuids = listOf("123e4567-e89b-12d3-a456-426614174000")))
        retrofit.pcb().reportOnlinePlayers(ServerMinecraftOnlinePlayersRequest(uuids = emptyList()))

        val request = server.takeRequest()
        assertEquals("/v3/server/players/online", request.path)
        assertEquals("""{"uuids":["123e4567-e89b-12d3-a456-426614174000"]}""", request.body.readUtf8())
        assertEquals("""{"uuids":[]}""", server.takeRequest().body.readUtf8())
    }

    private fun withServer(test: suspend (MockWebServer, Retrofit) -> Unit) = runBlocking {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setResponseCode(200).setBody("[]")) }
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            test(server, retrofit)
        }
    }
}
