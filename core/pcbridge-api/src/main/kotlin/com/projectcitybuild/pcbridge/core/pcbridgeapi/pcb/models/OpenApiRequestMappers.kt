package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequestPayload
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerStatsData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequestPayload
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequestPayload
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequestPayload
import java.util.UUID

fun PlayersStatsRequest.toOpenApiRequest(eventId: UUID) = StoreMinecraftStatsRequest(
    eventId = eventId,
    eventType = StoreMinecraftStatsRequest.EventType.minecraftPeriodPlayer_stats,
    payload = StoreMinecraftStatsRequestPayload(
        players =
            players.mapValues { (_, stats) ->
                MinecraftPlayerStatsData(
                    afkTime = stats.afkTime,
                    blocksPlaced = stats.blocksPlaced,
                    blocksDestroyed = stats.blocksDestroyed,
                    blocksTravelled = stats.blocksTravelled,
                    deaths = stats.deaths,
                    mobKills = stats.mobKills,
                    playerKills = stats.playerKills,
                )
            },
    ),
)

fun PlayerKillsRequest.toOpenApiRequests() = kills.map { kill ->
    MinecraftPlayerKillStoreRequest(
        eventId = UUID.fromString(kill.eventId),
        eventType = MinecraftPlayerKillStoreRequest.EventType.minecraftPeriodPlayer_kill,
        payload = MinecraftPlayerKillStoreRequestPayload(
            attackerUuid = UUID.fromString(kill.attackerUuid),
            victimUuid = UUID.fromString(kill.victimUuid),
            killedAt = kill.killedAt.toString(),
            weapon = kill.weapon,
        ),
    )
}

fun WorldTimesRequest.toOpenApiRequest(eventId: UUID) = StoreMinecraftPlayerWorldTimesRequest(
    eventId = eventId,
    eventType = StoreMinecraftPlayerWorldTimesRequest.EventType.minecraftPeriodPlayer_world_time,
    payload = StoreMinecraftPlayerWorldTimesRequestPayload(
        increments =
            increments.map {
                StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner(
                    playerUuid = UUID.fromString(it.playerUuid),
                    worldUuid = UUID.fromString(it.worldUuid),
                    gameMode =
                        when (it.gameMode.lowercase()) {
                            "survival" -> StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner.GameMode.survival
                            "creative" -> StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner.GameMode.creative
                            "adventure" -> StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner.GameMode.adventure
                            "spectator" -> StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner.GameMode.spectator
                            else -> error("Unsupported Minecraft game mode: ${it.gameMode}")
                        },
                    durationSeconds = it.durationSeconds,
                )
            },
    ),
)

fun MinecraftVoteRequest.toOpenApiRequest() = MinecraftVoteStoreRequest(
    eventId = UUID.fromString(eventId),
    eventType = MinecraftVoteStoreRequest.EventType.minecraftPeriodVote,
    payload = MinecraftVoteStoreRequestPayload(
        playerUuid = UUID.fromString(playerUuid),
        serviceName = serviceName,
        address = address,
        timestamp = timestamp,
        username = username,
        additionalData = additionalData,
    ),
)
