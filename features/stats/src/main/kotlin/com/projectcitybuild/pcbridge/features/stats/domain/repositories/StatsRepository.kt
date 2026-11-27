package com.projectcitybuild.pcbridge.features.stats.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKill
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKillsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerStats
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayersStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimeIncrement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.StatsHttpService

class StatsRepository(
    private val statsHttpService: StatsHttpService,
) {
    suspend fun increment(playerStats: Map<String, PlayerStats>) = statsHttpService.increment(PlayersStatsRequest(playerStats))

    suspend fun recordPlayerKills(kills: List<PlayerKill>) = statsHttpService.recordPlayerKills(PlayerKillsRequest(kills))

    suspend fun incrementWorldTimes(increments: List<WorldTimeIncrement>) =
        statsHttpService.incrementWorldTimes(WorldTimesRequest(increments))
}
