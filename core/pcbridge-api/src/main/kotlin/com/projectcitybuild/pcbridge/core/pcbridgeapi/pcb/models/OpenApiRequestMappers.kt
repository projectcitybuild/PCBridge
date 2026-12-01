package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequestKillsInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerWorldTimeStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerWorldTimeStoreRequestIncrementsInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftStatsStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftStatsStoreRequestPlayersValue
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequest
import java.util.UUID

fun PlayersStatsRequest.toOpenApiRequest() = MinecraftStatsStoreRequest(
    players =
        players.mapValues { (_, stats) ->
            MinecraftStatsStoreRequestPlayersValue(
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

fun WorldTimesRequest.toOpenApiRequest() = MinecraftPlayerWorldTimeStoreRequest(
    increments =
        increments.map {
            MinecraftPlayerWorldTimeStoreRequestIncrementsInner(
                playerUuid = UUID.fromString(it.playerUuid),
                worldUuid = UUID.fromString(it.worldUuid),
                gameMode =
                    when (it.gameMode.lowercase()) {
                        "survival" -> MinecraftPlayerWorldTimeStoreRequestIncrementsInner.GameMode.survival
                        "creative" -> MinecraftPlayerWorldTimeStoreRequestIncrementsInner.GameMode.creative
                        "adventure" -> MinecraftPlayerWorldTimeStoreRequestIncrementsInner.GameMode.adventure
                        "spectator" -> MinecraftPlayerWorldTimeStoreRequestIncrementsInner.GameMode.spectator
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
