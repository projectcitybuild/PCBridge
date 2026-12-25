package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.CosmeticHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CosmeticHttpServiceTest {
    @Test
    fun `reads the cosmetics with all their settings`() = runBlocking {
        val settings = """{"particle":{"type":"dust","colors":["#FFC15E"],"count":1,"spread":0.12}}"""
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setBody(
                    """{"cosmetics":[{"id":"trail.sunset","name":"Sunset","schema_version":1,"settings":$settings}]}""",
                ),
            )
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            val cosmetic = CosmeticHttpService(retrofit, ResponseParser()).all().single()

            assertEquals("GET /v3/server/cosmetics", server.takeRequest().let { "${it.method} ${it.path}" })
            assertEquals(listOf("trail.sunset", "Sunset", 1), listOf(cosmetic.id, cosmetic.name, cosmetic.schemaVersion))
            assertEquals(JsonParser.parseString(settings), Gson().toJsonTree(cosmetic.settings))
        }
    }
}
