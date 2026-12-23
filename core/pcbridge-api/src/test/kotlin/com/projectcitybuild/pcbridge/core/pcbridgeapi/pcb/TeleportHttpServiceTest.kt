package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.TeleportHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class TeleportHttpServiceTest {
    private val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
    private val teleportId = UUID.fromString("0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d")

    @Test
    fun `reads a teleport of the player`() = runBlocking {
        withService { server, service ->
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                        "id": "$teleportId",
                        "from": {
                            "world_uuid": "123e4567-e89b-12d3-a456-426614174000", "world_name": "survival",
                            "x": 10.5, "y": 64, "z": -20.25, "pitch": 30, "yaw": -90
                        },
                        "to": {
                            "world_uuid": "7b1f3c9e-2a4d-4e8f-9c0b-1d2e3f4a5b6c", "world_name": "creative",
                            "x": 300, "y": 70, "z": 12, "pitch": 0, "yaw": 180
                        },
                        "teleported_at": "2026-12-02T16:30:00.123000Z"
                    }
                    """.trimIndent(),
                ),
            )

            val teleport = service.get(playerUUID, teleportId)

            assertEquals("/v3/players/$playerUUID/teleports/$teleportId", server.takeRequest().path)
            assertEquals("survival", teleport?.from?.worldName)
            assertEquals(-20.25, teleport?.from?.z)
            assertEquals("7b1f3c9e-2a4d-4e8f-9c0b-1d2e3f4a5b6c", teleport?.to?.worldUuid)
        }
    }

    @Test
    fun `requests the selected page of the history`() = runBlocking {
        withService { server, service ->
            server.enqueue(
                MockResponse().setBody(
                    """{"data": [], "links": [], "current_page": 3, "last_page": 3, "per_page": 10, "total": 20}""",
                ),
            )

            val teleports = service.all(playerUUID, page = 3, size = 10)

            val url = server.takeRequest().requestUrl
            assertEquals("/v3/players/$playerUUID/teleports", url?.encodedPath)
            assertEquals("3", url?.queryParameter("page"))
            assertEquals("10", url?.queryParameter("page_size"))
            assertEquals(3, teleports.currentPage)
        }
    }

    @Test
    fun `a teleport that PCB does not find is null`() = runBlocking {
        withService { server, service ->
            server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message": "Not found"}"""))

            assertNull(service.get(playerUUID, teleportId))
        }
    }

    private suspend fun withService(block: suspend (MockWebServer, TeleportHttpService) -> Unit) {
        MockWebServer().use { server ->
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            block(server, TeleportHttpService(retrofit, ResponseParser()))
        }
    }
}
