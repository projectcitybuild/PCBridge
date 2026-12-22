package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertEvidence
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertFinding
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreSecurityAlertRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerAlertHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import retrofit2.HttpException
import java.util.UUID

class ServerAlertHttpServiceTest {
    @Test
    fun `posts the alert payload to the server alerts endpoint`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = ServerAlertHttpService(retrofit)
            service.createAlert(alert())

            val request = server.takeRequest()
            assertEquals("/v3/server/alerts", request.path)
            assertEquals("POST", request.method)
            val body = request.body.readUtf8()
            assertEquals(
                JsonParser.parseString(
                    """
                    {
                      "event_id": "8a59bca2-3904-4a12-a146-0f73499e786d",
                      "type": "inventory.invalid_item",
                      "detector": "watchdog.invalid_item",
                      "severity": "high",
                      "occurred_at": "2026-12-01T00:00:00Z",
                      "title": "Title",
                      "description": "Description",
                      "deduplication_key": "key",
                      "evidence": {
                        "findings": [
                          {
                            "rule_identifier": "invalid_material",
                            "severity": "high",
                            "explanation": "a <= b",
                            "location": "slot 1",
                            "item_fingerprint": "fingerprint",
                            "item_metadata": {"material": "STONE"},
                            "evidence": "evidence"
                          }
                        ]
                      }
                    }
                    """,
                ),
                JsonParser.parseString(body),
            )
            // The watchdog limits the size of the alert before HTML escaping.
            assertTrue(body.contains("a <= b"))
        }
    }

    @Test
    fun `does not convert a conflict acknowledgement into success`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(409)
                    .setBody("""{"message":"duplicate"}"""),
            )
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = ServerAlertHttpService(retrofit)

            val failure = assertThrows<HttpException> {
                runBlocking { service.createAlert(alert()) }
            }
            assertEquals(409, failure.code())
        }
    }

    private fun alert() = StoreSecurityAlertRequest(
        eventId = UUID.fromString("8a59bca2-3904-4a12-a146-0f73499e786d"),
        type = "inventory.invalid_item",
        detector = "watchdog.invalid_item",
        severity = SecurityAlertSeverity.high,
        occurredAt = "2026-12-01T00:00:00Z",
        title = "Title",
        description = "Description",
        deduplicationKey = "key",
        evidence = SecurityAlertEvidence(
            findings = listOf(
                SecurityAlertFinding(
                    ruleIdentifier = "invalid_material",
                    severity = SecurityAlertSeverity.high,
                    explanation = "a <= b",
                    location = "slot 1",
                    itemFingerprint = "fingerprint",
                    itemMetadata = mapOf("material" to "STONE"),
                    evidence = "evidence",
                ),
            ),
        ),
    )
}
