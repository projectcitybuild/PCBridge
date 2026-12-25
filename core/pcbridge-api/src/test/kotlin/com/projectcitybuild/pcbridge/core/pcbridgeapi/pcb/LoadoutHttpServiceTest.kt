package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.LoadoutHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class LoadoutHttpServiceTest {
    @Test
    fun `sends the full loadout, also when it is empty`() = runBlocking {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setResponseCode(204)) }
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = LoadoutHttpService(retrofit, ResponseParser())
            val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
            val changedAt = Instant.parse("2026-05-10T11:00:00.123Z")

            service.save(playerUUID, listOf("trail.flame", "pet.cat"), changedAt)
            service.save(playerUUID, emptyList(), changedAt)

            val request = server.takeRequest()
            assertEquals("PUT /v3/players/$playerUUID/loadout", "${request.method} ${request.path}")
            assertEquals(
                JsonParser.parseString(
                    """{"cosmetic_ids":["trail.flame","pet.cat"],"changed_at":"2026-05-10T11:00:00.123Z"}""",
                ),
                JsonParser.parseString(request.body.readUtf8()),
            )
            assertEquals(
                JsonParser.parseString("""{"cosmetic_ids":[],"changed_at":"2026-05-10T11:00:00.123Z"}"""),
                JsonParser.parseString(server.takeRequest().body.readUtf8()),
            )
        }
    }
}
