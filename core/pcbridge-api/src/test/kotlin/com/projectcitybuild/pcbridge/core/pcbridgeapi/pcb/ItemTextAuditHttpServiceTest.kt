package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ItemContentAuditMetadata
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequestPlayer
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ItemTextAuditHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class ItemTextAuditHttpServiceTest {
    @Test
    fun `posts audit event using the shared item text audit contract`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = ItemTextAuditHttpService(retrofit, ResponseParser())
            val event = StoreItemContentAuditRequest(
                eventId = UUID.fromString("e306d7a8-9194-44c0-9c0d-44d4986311bd"),
                occurredAt = "2026-12-01T00:00:00Z",
                player = StoreItemContentAuditRequestPlayer(
                    uuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                    name = "Builder",
                ),
                contentType = StoreItemContentAuditRequest.ContentType.book,
                content = "Current page text",
                textFields = mapOf(
                    "book.pages[0]" to "Current page text",
                    "book.title" to "Field notes",
                    "book.author" to "Builder",
                ),
                metadata = ItemContentAuditMetadata(
                    pageCount = 1,
                    title = "Field notes",
                    author = "Builder",
                ),
            )

            service.record(event)

            val request = server.takeRequest()
            assertEquals("/v3/server/audit/item-content", request.path)
            assertEquals("POST", request.method)
            val body = JsonParser.parseString(request.body.readUtf8())
            val fixture = JsonParser.parseString(
                requireNotNull(javaClass.getResource("/contracts/item-text-audit-event.json")).readText(),
            )
            assertEquals(fixture, body)
        }
    }
}
