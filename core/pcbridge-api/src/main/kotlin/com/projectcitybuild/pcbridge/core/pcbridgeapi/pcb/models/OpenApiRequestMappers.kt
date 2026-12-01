package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequestKillsInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerStatsData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequestIncrementsInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import java.util.UUID

fun PlayersStatsRequest.toOpenApiRequest() = StoreMinecraftStatsRequest(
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
)

fun PlayerKillsRequest.toOpenApiRequest() = MinecraftPlayerKillStoreRequest(
    kills =
        kills.map {
            MinecraftPlayerKillStoreRequestKillsInner(
                eventId = UUID.fromString(it.eventId),
                attackerUuid = it.attackerUuid,
                victimUuid = it.victimUuid,
                killedAt = it.killedAt.toString(),
                weapon = it.weapon,
            )
        }.toSet(),
)

fun WorldTimesRequest.toOpenApiRequest() = StoreMinecraftPlayerWorldTimesRequest(
    increments =
        increments.map {
            StoreMinecraftPlayerWorldTimesRequestIncrementsInner(
                playerUuid = UUID.fromString(it.playerUuid),
                worldUuid = UUID.fromString(it.worldUuid),
                gameMode =
                    when (it.gameMode.lowercase()) {
                        "survival" -> StoreMinecraftPlayerWorldTimesRequestIncrementsInner.GameMode.survival
                        "creative" -> StoreMinecraftPlayerWorldTimesRequestIncrementsInner.GameMode.creative
                        "adventure" -> StoreMinecraftPlayerWorldTimesRequestIncrementsInner.GameMode.adventure
                        "spectator" -> StoreMinecraftPlayerWorldTimesRequestIncrementsInner.GameMode.spectator
                        else -> error("Unsupported Minecraft game mode: ${it.gameMode}")
                    },
                durationSeconds = it.durationSeconds,
            )
        },
)

fun MinecraftVoteRequest.toOpenApiRequest() = MinecraftVoteStoreRequest(
    eventId = UUID.fromString(eventId),
    playerUuid = playerUuid,
    serviceName = serviceName,
    address = address,
    timestamp = timestamp,
    username = username,
    additionalData = additionalData,
)
