package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKill
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKillsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerStats
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayersStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimeIncrement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toOpenApiRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant

class PlayerStatsSerializationTest {
    @Test
    fun `serializes detailed player activity batches with snake case fields`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(204))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()
            val killedAt = Instant.parse("2026-11-27T12:30:45Z")

            retrofit.pcb().recordPlayerKills(
                PlayerKillsRequest(
                    kills = listOf(
                        PlayerKill(
                            eventId = "8a59bca2-3904-4a12-a146-0f73499e786d",
                            attackerUuid = "attacker-uuid",
                            victimUuid = "victim-uuid",
                            weapon = null,
                            killedAt = killedAt,
                        ),
                    ),
                ).toOpenApiRequest(),
            )
            retrofit.pcb().incrementWorldTimes(
                WorldTimesRequest(
                    increments = listOf(
                        WorldTimeIncrement(
                            playerUuid = "f6b6e5f0-b1a3-4f4a-a227-6c27419a9bf0",
                            worldUuid = "8a59bca2-3904-4a12-a146-0f73499e786d",
                            gameMode = "survival",
                            durationSeconds = 12,
                        ),
                    ),
                ).toOpenApiRequest(),
            )

            val kill = JsonParser.parseString(server.takeRequest().body.readUtf8())
                .asJsonObject
                .getAsJsonArray("kills")
                .single()
                .asJsonObject
            assertEquals("8a59bca2-3904-4a12-a146-0f73499e786d", kill.get("event_id").asString)
            assertEquals("attacker-uuid", kill.get("attacker_uuid").asString)
            assertEquals("victim-uuid", kill.get("victim_uuid").asString)
            assertEquals(killedAt.toString(), kill.get("killed_at").asString)
            assertEquals(null, kill.get("weapon"))

            val increment = JsonParser.parseString(server.takeRequest().body.readUtf8())
                .asJsonObject
                .getAsJsonArray("increments")
                .single()
                .asJsonObject
            assertEquals("f6b6e5f0-b1a3-4f4a-a227-6c27419a9bf0", increment.get("player_uuid").asString)
            assertEquals("8a59bca2-3904-4a12-a146-0f73499e786d", increment.get("world_uuid").asString)
            assertEquals("survival", increment.get("game_mode").asString)
            assertEquals(12L, increment.get("duration_seconds").asLong)
        }
    }

    @Test
    fun `serializes existing and new counters with snake case field names`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200))
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            retrofit.pcb().incrementStats(
                PlayersStatsRequest(
                    players = mapOf(
                        "player-uuid" to PlayerStats(
                            afkTime = 1,
                            blocksPlaced = 2,
                            blocksDestroyed = 3,
                            blocksTravelled = 4,
                            deaths = 5,
                            mobKills = 6,
                            playerKills = 7,
                        ),
                    ),
                ).toOpenApiRequest(),
            )

            val playerStats = JsonParser.parseString(server.takeRequest().body.readUtf8())
                .asJsonObject
                .getAsJsonObject("players")
                .getAsJsonObject("player-uuid")
            assertEquals(1L, playerStats.get("afk_time").asLong)
            assertEquals(2L, playerStats.get("blocks_placed").asLong)
            assertEquals(3L, playerStats.get("blocks_destroyed").asLong)
            assertEquals(4L, playerStats.get("blocks_travelled").asLong)
            assertEquals(5L, playerStats.get("deaths").asLong)
            assertEquals(6L, playerStats.get("mob_kills").asLong)
            assertEquals(7L, playerStats.get("player_kills").asLong)
        }
    }
}
