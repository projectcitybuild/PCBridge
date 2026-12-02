package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKill
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKillsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerStats
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayersStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimeIncrement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toOpenApiRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toOpenApiRequests
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class OpenApiRequestMappersTest {
    @Test
    fun `maps stats into the versioned event envelope`() {
        val eventId = UUID.fromString("8a59bca2-3904-4a12-a146-0f73499e786d")
        val playerUuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09"

        val request = PlayersStatsRequest(
            players = mapOf(playerUuid to PlayerStats(blocksPlaced = 7)),
        ).toOpenApiRequest(eventId)

        assertEquals(eventId, request.eventId)
        assertEquals(StoreMinecraftStatsRequest.EventType.minecraftPeriodPlayer_stats, request.eventType)
        assertEquals(7, request.payload.players.getValue(playerUuid).blocksPlaced)
    }

    @Test
    fun `maps each player kill to an idempotent event envelope`() {
        val eventId = UUID.fromString("8a59bca2-3904-4a12-a146-0f73499e786d")

        val request = PlayerKillsRequest(
            kills = listOf(
                PlayerKill(
                    eventId = eventId.toString(),
                    attackerUuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09",
                    victimUuid = "2f7b7b2c-2aa7-4e16-a97e-aea15be262d3",
                    weapon = "sword",
                    killedAt = Instant.parse("2025-01-01T00:00:00Z"),
                ),
            ),
        ).toOpenApiRequests()

        assertEquals(1, request.size)
        assertEquals(eventId, request.single().eventId)
        assertEquals(
            MinecraftPlayerKillStoreRequest.EventType.minecraftPeriodPlayer_kill,
            request.single().eventType,
        )
        assertEquals(
            UUID.fromString("2f7b7b2c-2aa7-4e16-a97e-aea15be262d3"),
            request.single().payload.victimUuid,
        )
    }

    @Test
    fun `maps world time increments inside the event payload`() {
        val eventId = UUID.fromString("8a59bca2-3904-4a12-a146-0f73499e786d")
        val playerUuid = "652a2bc4-e8cd-405d-b7b6-98156ee2dc09"
        val worldUuid = "2f7b7b2c-2aa7-4e16-a97e-aea15be262d3"

        val request = WorldTimesRequest(
            increments = listOf(
                WorldTimeIncrement(
                    playerUuid = playerUuid,
                    worldUuid = worldUuid,
                    gameMode = "survival",
                    durationSeconds = 120,
                ),
            ),
        ).toOpenApiRequest(eventId)

        assertEquals(eventId, request.eventId)
        assertEquals(
            StoreMinecraftPlayerWorldTimesRequest.EventType.minecraftPeriodPlayer_world_time,
            request.eventType,
        )
        assertEquals(UUID.fromString(playerUuid), request.payload.increments.single().playerUuid)
        assertEquals(120, request.payload.increments.single().durationSeconds)
    }
}
