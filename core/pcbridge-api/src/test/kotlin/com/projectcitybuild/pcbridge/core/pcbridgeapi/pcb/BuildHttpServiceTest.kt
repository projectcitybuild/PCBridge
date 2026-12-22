package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.BuildHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class BuildHttpServiceTest {
    @Test
    fun `sends only the edited field, because the API also changes a field that is null`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":42,"name":"Castle"}"""))
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val playerUUID = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")

            BuildHttpService(retrofit, ResponseParser()).set(
                id = 42,
                playerUUID = playerUUID,
                name = null,
                description = null,
                lore = "A legend",
            )

            val request = server.takeRequest()
            assertEquals("PATCH", request.method)
            assertEquals("/v3/builds/42/set", request.path)
            assertEquals(
                JsonParser.parseString("""{"player_uuid":"$playerUUID","lore":"A legend"}"""),
                JsonParser.parseString(request.body.readUtf8()),
            )
        }
    }
}
