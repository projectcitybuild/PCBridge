package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerStats
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayersStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlayerStatsSerializationTest {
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
                ),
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
