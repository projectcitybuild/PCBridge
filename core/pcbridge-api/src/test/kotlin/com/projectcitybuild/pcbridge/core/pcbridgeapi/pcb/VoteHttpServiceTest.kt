package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.MinecraftVoteRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteRecordResult
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import retrofit2.HttpException

class VoteHttpServiceTest {
    @Test
    fun `submits vote fields to authenticated endpoint without server id`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":42}"""))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val service = VoteHttpService(retrofit, ResponseParser())

            assertEquals(
                VoteRecordResult.CREATED,
                service.record(
                    MinecraftVoteRequest(
                        eventId = "8a59bca2-3904-4a12-a146-0f73499e786d",
                        playerUuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                        username = "ExamplePlayer",
                        serviceName = "ExampleVoteSite",
                        address = "203.0.113.10",
                        timestamp = 1735689600123,
                    ),
                ),
            )

            val request = server.takeRequest()
            assertEquals("/v3/server/votes", request.path)
            assertEquals("POST", request.method)
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
            val payload = JsonParser.parseString(request.body.readUtf8()).asJsonObject
            assertEquals("8a59bca2-3904-4a12-a146-0f73499e786d", payload.get("event_id").asString)
            assertEquals("minecraft.vote", payload.get("event_type").asString)
            val vote = payload.getAsJsonObject("payload")
            assertEquals("652a2bc4-e8cd-405d-b7b6-98156ee2dc09", vote.get("player_uuid").asString)
            assertEquals("ExamplePlayer", vote.get("username").asString)
            assertEquals("ExampleVoteSite", vote.get("service_name").asString)
            assertEquals("203.0.113.10", vote.get("address").asString)
            assertEquals(1735689600123L, vote.get("timestamp").asLong)
            assertNull(payload.get("server_id"))
            assertFalse(vote.has("additional_data"))
        }
    }

    @Test
    fun `reports an idempotent API duplicate without treating it as newly created`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":42}"""))
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            val result = VoteHttpService(retrofit, ResponseParser()).record(voteRequest())

            assertEquals(VoteRecordResult.ALREADY_RECORDED, result)
            server.takeRequest()
        }
    }

    @Test
    fun `surfaces unexpected successful API response with its HTTP status`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(202).setBody("""{"id":42}"""))
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            val failure = assertThrows(HttpException::class.java) {
                runBlocking {
                    VoteHttpService(retrofit, ResponseParser()).record(voteRequest())
                }
            }

            assertEquals(202, failure.code())
        }
    }

    @Test
    fun `surfaces rejected API response with its HTTP status`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(422).setBody("""{"message":"invalid"}"""))
            server.start()
            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            val failure = assertThrows(HttpException::class.java) {
                runBlocking {
                    VoteHttpService(retrofit, ResponseParser()).record(voteRequest())
                }
            }

            assertEquals(422, failure.code())
        }
    }

    private fun voteRequest() = MinecraftVoteRequest(
        eventId = "8a59bca2-3904-4a12-a146-0f73499e786d",
        playerUuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
        username = "ExamplePlayer",
        serviceName = "ExampleVoteSite",
        address = "203.0.113.10",
        timestamp = 1735689600123,
    )
}
