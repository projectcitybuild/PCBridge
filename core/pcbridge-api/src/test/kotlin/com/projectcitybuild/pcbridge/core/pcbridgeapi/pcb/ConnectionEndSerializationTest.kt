package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ConnectionEndSerializationTest {
    @Test
    fun `serializes logout location as form fields`() = runBlocking {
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
                uuid = playerUUID.toString(),
                sessionSeconds = 42,
                worldUUID = worldUUID.toString(),
                x = 12.5,
                y = 64.0,
                z = -8.25,
                pitch = 30.0,
                yaw = 180.0,
            )

            val request = server.takeRequest()
            assertEquals("/v3/server/connection/end", request.path)
            assertEquals("POST", request.method)
            val body = request.body.readUtf8()
            assertTrue(body.contains("uuid=$playerUUID"))
            assertTrue(body.contains("session_seconds=42"))
            assertTrue(body.contains("world_uuid=$worldUUID"))
            assertTrue(body.contains("x=12.5"))
            assertTrue(body.contains("y=64.0"))
            assertTrue(body.contains("z=-8.25"))
            assertTrue(body.contains("pitch=30.0"))
            assertTrue(body.contains("yaw=180.0"))
        }
    }
}
