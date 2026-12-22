package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionEndRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class ConnectionEndSerializationTest {
    @Test
    fun `serializes logout location as JSON`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val playerUUID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000")
            val worldUUID = UUID.fromString("123e4567-e89b-12d3-a456-426614174001")

            retrofit.pcb().connectionEnd(
                ServerMinecraftConnectionEndRequest(
                    uuid = playerUUID.toString(),
                    sessionSeconds = 42,
                    worldUuid = worldUUID,
                    x = 12.5,
                    y = 64.0,
                    z = -8.25,
                    pitch = 30.0,
                    yaw = 180.0,
                ),
            )

            val request = server.takeRequest()
            assertEquals("/v3/server/connection/end", request.path)
            assertEquals("POST", request.method)
            assertEquals(
                JsonParser.parseString(
                    """
                    {
                      "uuid": "$playerUUID",
                      "session_seconds": 42,
                      "world_uuid": "$worldUUID",
                      "x": 12.5,
                      "y": 64.0,
                      "z": -8.25,
                      "pitch": 30.0,
                      "yaw": 180.0
                    }
                    """,
                ),
                JsonParser.parseString(request.body.readUtf8()),
            )
        }
    }
}
