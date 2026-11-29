package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MinecraftPlayerNicknameChangeHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class MinecraftPlayerNicknameChangeHttpServiceTest {
    @Test
    fun `records nickname change using authenticated server API`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            val service = MinecraftPlayerNicknameChangeHttpService(retrofit, ResponseParser())
            val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
            service.record(playerUUID, "City Builder")
            service.record(playerUUID, null)

            val request = server.takeRequest()
            assertEquals("/v3/server/players/nickname-changes", request.path)
            assertEquals("POST", request.method)
            val payload = JsonParser.parseString(request.body.readUtf8()).asJsonObject
            assertEquals("652a2bc4-e8cd-405d-b7b6-98156ee2dc09", payload.get("uuid").asString)
            assertEquals("City Builder", payload.get("new_nickname").asString)

            val clearNicknameRequest = server.takeRequest()
            val clearNicknamePayload = JsonParser.parseString(clearNicknameRequest.body.readUtf8()).asJsonObject
            assertEquals("652a2bc4-e8cd-405d-b7b6-98156ee2dc09", clearNicknamePayload.get("uuid").asString)
            assertEquals(false, clearNicknamePayload.has("new_nickname"))
        }
    }
}
