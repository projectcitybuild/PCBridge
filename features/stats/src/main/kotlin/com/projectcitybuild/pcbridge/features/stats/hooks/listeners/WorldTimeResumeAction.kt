package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import org.bukkit.entity.Player

/**
 * Starts to count the world time of each online player after a hot reload,
 * as when the player joins.
 */
class WorldTimeResumeAction(
    private val statsCollector: StatsCollector,
) : OnlinePlayerResumeAction {
    override suspend fun resume(player: Player) {
        statsCollector.updateWorldTime(
            playerUuid = player.uniqueId,
            worldUuid = player.world.uid,
            gameMode = player.gameMode,
        )
    }
}
