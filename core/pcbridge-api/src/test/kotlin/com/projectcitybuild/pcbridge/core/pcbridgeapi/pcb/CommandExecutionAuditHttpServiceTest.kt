package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionBatchRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.CommandExecutionAuditHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CommandExecutionAuditHttpServiceTest {
    @Test
    fun `sends command execution events as a batch to the audit endpoint`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = CommandExecutionAuditHttpService(retrofit, ResponseParser())

            service.record(
                CommandExecutionBatchRequest(
                    events = listOf(
                        CommandExecutionEvent(
                            id = "e306d7a8-9194-44c0-9c0d-44d4986311bd",
                            playerUUID = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                            elevationId = 82,
                            worldUUID = "123e4567-e89b-12d3-a456-426614174000",
                            actorType = "player",
                            commandRoot = "time",
                            commandInput = null,
                            x = 123.5,
                            y = 64.0,
                            z = -45.25,
                            pitch = 30.0f,
                            yaw = 180.0f,
                            wasOp = true,
                            outcome = "unknown",
                            createdAt = "2026-12-01T00:00:00Z",
                        ),
                    ),
                ),
            )

            val request = server.takeRequest()
            assertEquals("/v3/server/audit/command-executions", request.path)
            assertEquals("POST", request.method)
            val event = JsonParser.parseString(request.body.readUtf8())
                .asJsonObject
                .getAsJsonArray("events")
                .single()
                .asJsonObject
            assertEquals("e306d7a8-9194-44c0-9c0d-44d4986311bd", event.get("id").asString)
            assertEquals("652a2bc4-e8cd-405d-b7b6-98156ee2dc09", event.get("player_uuid").asString)
            assertEquals(82, event.get("elevation_id").asInt)
            assertEquals("123e4567-e89b-12d3-a456-426614174000", event.get("world_uuid").asString)
            assertEquals(true, event.get("command_input").isJsonNull)
            assertEquals(123.5, event.get("x").asDouble)
            assertEquals(64.0, event.get("y").asDouble)
            assertEquals(-45.25, event.get("z").asDouble)
            assertEquals(30.0, event.get("pitch").asDouble)
            assertEquals(180.0, event.get("yaw").asDouble)
            assertEquals("unknown", event.get("outcome").asString)
        }
    }
}
