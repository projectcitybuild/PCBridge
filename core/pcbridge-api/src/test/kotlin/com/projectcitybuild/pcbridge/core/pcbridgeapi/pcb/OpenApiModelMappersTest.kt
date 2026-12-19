package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toDomain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OpenApiModelMappersTest {
    @Test
    fun `maps authorization response`() {
        val authorization = Gson()
            .fromJson(
                """
                {
                  "bans": null,
                  "player": {
                    "roles": [],
                    "badges": [],
                    "account": null,
                    "player": {
                      "id": 7,
                      "uuid": "123e4567-e89b-12d3-a456-426614174000",
                      "connection_flagged": true
                    },
                    "elevation": null
                  }
                }
                """.trimIndent(),
                MinecraftConnectionAuthData::class.java,
            ).toDomain()

        assertTrue(authorization.player?.player?.connectionFlagged == true)
        // Older API versions don't send social data
        assertEquals(emptyList<String>(), authorization.player?.social?.blockedUuids)
        assertEquals(0, authorization.player?.social?.incomingFriendRequests)
    }

    @Test
    fun `maps social data in authorization response`() {
        val authorization = Gson()
            .fromJson(
                """
                {
                  "bans": null,
                  "player": {
                    "roles": [],
                    "badges": [],
                    "account": null,
                    "player": {
                      "id": 7,
                      "uuid": "123e4567-e89b-12d3-a456-426614174000",
                      "connection_flagged": false
                    },
                    "elevation": null,
                    "social": {
                      "blocked_uuids": ["8a59bca2-3904-4a12-a146-0f73499e786d"],
                      "incoming_friend_requests": 2
                    }
                  }
                }
                """.trimIndent(),
                MinecraftConnectionAuthData::class.java,
            ).toDomain()

        assertEquals(listOf("8a59bca2-3904-4a12-a146-0f73499e786d"), authorization.player?.social?.blockedUuids)
        assertEquals(2, authorization.player?.social?.incomingFriendRequests)
    }

    @Test
    fun `maps generated home fields into the domain model`() {
        val home = MinecraftHomeData(
            id = 42,
            playerId = 7,
            name = "base",
            world = "world",
            x = "10.5".toBigDecimal(),
            y = "64".toBigDecimal(),
            z = "-3.25".toBigDecimal(),
            pitch = "1.5",
            yaw = "2.5",
            createdAt = "2026-11-27T12:30:45.000000Z",
            updatedAt = "2026-11-28T12:30:45.000000Z",
        ).toDomain()

        assertEquals(42, home.id)
        assertEquals(10.5, home.x)
        assertEquals(64.0, home.y)
        assertEquals(-3.25, home.z)
        assertEquals(1.5f, home.pitch)
        assertEquals(2.5f, home.yaw)
        assertEquals("2026-11-27T12:30:45", home.createdAt.toString())
        assertEquals("2026-11-28T12:30:45", home.updatedAt.toString())
    }

    @Test
    fun `maps generated player ban enum and timestamps into the domain model`() {
        val ban = MinecraftPlayerBanData(
            id = 12,
            bannedPlayerId = 7,
            bannedAliasAtTime = "ExamplePlayer",
            bannerPlayerId = null,
            reason = "test",
            additionalInfo = null,
            expiresAt = null,
            createdAt = "2026-11-27T12:30:45.000000Z",
            updatedAt = "2026-11-28T12:30:45.000000Z",
            unbannedAt = "2026-11-28T12:30:45.000000Z",
            unbannerPlayerId = null,
            unbanType = "manual",
        ).toDomain()

        assertEquals("manual", ban.unbanType)
        assertFalse(ban.isActive)
    }
}
