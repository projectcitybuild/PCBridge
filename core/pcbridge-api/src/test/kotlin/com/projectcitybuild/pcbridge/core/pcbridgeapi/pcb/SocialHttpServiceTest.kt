package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequestOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.SocialHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID

class SocialHttpServiceTest {
    private val player = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
    private val target = UUID.fromString("8a59bca2-3904-4a12-a146-0f73499e786d")

    private fun <T> withService(
        vararg responses: MockResponse,
        block: suspend (SocialHttpService, MockWebServer) -> T,
    ): T = MockWebServer().use { server ->
        responses.forEach(server::enqueue)
        server.start()
        val retrofit = PCBClientFactory(
            authToken = "test-token",
            baseUrl = server.url("/").toString(),
            logger = null,
            openTelemetry = OpenTelemetry.noop(),
        ).build()
        runBlocking { block(SocialHttpService(retrofit, ResponseParser()), server) }
    }

    @Test
    fun `blocks a player and returns every UUID on their account`() = withService(
        MockResponse().setResponseCode(201).setBody(
            """{"name":"Steve","uuids":["$target","11111111-2222-3333-4444-555555555555"],"since":"2026-12-19T00:00:00.000000Z"}""",
        ),
    ) { service, server ->
        val blocked = service.block(player, target)

        assertEquals("Steve", blocked.name)
        assertEquals(listOf(target, UUID.fromString("11111111-2222-3333-4444-555555555555")), blocked.uuids)

        val request = server.takeRequest()
        assertEquals("/v3/players/$player/blocks", request.path)
        assertEquals("POST", request.method)
        assertEquals("target_uuid=$target", request.body.readUtf8())
    }

    @Test
    fun `unblocks a player`() = withService(
        MockResponse().setResponseCode(200).setBody("[]"),
    ) { service, server ->
        service.unblock(player, target)

        val request = server.takeRequest()
        assertEquals("/v3/players/$player/blocks/$target", request.path)
        assertEquals("DELETE", request.method)
    }

    @Test
    fun `maps the friend request outcome`() = withService(
        MockResponse().setResponseCode(201).setBody("""{"outcome":"sent"}"""),
        MockResponse().setResponseCode(201).setBody("""{"outcome":"accepted"}"""),
    ) { service, server ->
        assertEquals(FriendRequestOutcome.SENT, service.sendFriendRequest(player, target))
        assertEquals(FriendRequestOutcome.ACCEPTED, service.sendFriendRequest(player, target))

        val request = server.takeRequest()
        assertEquals("/v3/players/$player/friend-requests", request.path)
        assertEquals("POST", request.method)
    }

    @Test
    fun `accepts and declines friend requests`() = withService(
        MockResponse().setResponseCode(200).setBody("[]"),
        MockResponse().setResponseCode(200).setBody("[]"),
    ) { service, server ->
        service.acceptFriendRequest(player, target)
        service.declineFriendRequest(player, target)

        server.takeRequest().let {
            assertEquals("/v3/players/$player/friend-requests/$target/accept", it.path)
            assertEquals("POST", it.method)
        }
        server.takeRequest().let {
            assertEquals("/v3/players/$player/friend-requests/$target", it.path)
            assertEquals("DELETE", it.method)
        }
    }

    @Test
    fun `lists friends and friend requests`() = withService(
        MockResponse().setResponseCode(200).setBody(
            """{"data":[{"name":"Alex","uuids":["$target"],"since":"2026-12-19T00:00:00.000000Z"}]}""",
        ),
        MockResponse().setResponseCode(200).setBody(
            """{"incoming":[{"name":"Alex","uuids":["$target"],"since":"2026-12-19T00:00:00.000000Z"}],"outgoing":[]}""",
        ),
    ) { service, _ ->
        assertEquals(listOf("Alex"), service.friends(player).map { it.name })

        val requests = service.friendRequests(player)
        assertEquals(listOf("Alex"), requests.incoming.map { it.name })
        assertEquals(emptyList<String>(), requests.outgoing.map { it.name })
    }

    @Test
    fun `keeps the API message when a friend request is forbidden`() = withService(
        MockResponse().setResponseCode(403).setBody(
            """{"id":"friend_request_unavailable","message":"Unable to send a friend request to that player."}""",
        ),
    ) { service, _ ->
        val error = assertThrows(ResponseParserError.Forbidden::class.java) {
            runBlocking { service.sendFriendRequest(player, target) }
        }
        assertEquals("Unable to send a friend request to that player.", error.message)
    }
}
