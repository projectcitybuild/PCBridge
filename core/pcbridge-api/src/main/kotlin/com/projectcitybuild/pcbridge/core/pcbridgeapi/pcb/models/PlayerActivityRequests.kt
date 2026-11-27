package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import java.time.Instant

data class PlayerKill(
    val eventId: String,
    val attackerUuid: String,
    val victimUuid: String,
    val weapon: String?,
    val killedAt: Instant,
)

data class PlayerKillsRequest(
    val kills: List<PlayerKill>,
)

data class WorldTimeIncrement(
    val playerUuid: String,
    val worldUuid: String,
    val gameMode: String,
    val durationSeconds: Long,
)

data class WorldTimesRequest(
    val increments: List<WorldTimeIncrement>,
)
