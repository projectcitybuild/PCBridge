package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

data class PlayerStats(
    val afkTime: Long? = null,
    val blocksPlaced: Long? = null,
    val blocksDestroyed: Long? = null,
    val blocksTravelled: Long? = null,
    val deaths: Long? = null,
    val mobKills: Long? = null,
    val playerKills: Long? = null,
)

data class PlayersStatsRequest(
    val players: Map<String, PlayerStats>,
)