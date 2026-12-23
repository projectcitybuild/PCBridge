package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.TeleportMode
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class PlayerHttpServiceTest {
    private val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")

    @Test
    fun `sends only the teleport mode, thus other player data does not change`() = runBlocking {
        withService { server, service ->
            server.enqueue(MockResponse().setBody("{}"))

            service.setTeleportMode(playerUUID, TeleportMode.auto)

            val request = server.takeRequest()
            assertEquals("PATCH", request.method)
            assertEquals("/v3/players/$playerUUID", request.path)
            assertEquals(
                JsonParser.parseString("""{"teleport_mode": "auto"}"""),
                JsonParser.parseString(request.body.readUtf8()),
            )
        }
    }

    private suspend fun withService(block: suspend (MockWebServer, PlayerHttpService) -> Unit) {
        MockWebServer().use { server ->
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            block(server, PlayerHttpService(retrofit, ResponseParser()))
        }
    }
}
