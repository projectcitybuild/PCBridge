package com.projectcitybuild.pcbridge.features.gameplay.hooks.listeners

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.PlayerSpeedService
import com.projectcitybuild.pcbridge.features.gameplay.gameplayTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import kotlinx.coroutines.CancellationException
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Restores the player's fly and walk speeds on join
 */
class PlayerSpeedJoinListener(
    private val speedService: PlayerSpeedService,
) : Listener,
    MissedJoinAction {
    @EventHandler
    suspend fun onPlayerJoin(event: PlayerJoinEvent) = event.traced(gameplayTracer, this::class.java) {
        restoreSpeeds(event.player)
    }

    override suspend fun onMissedJoin(player: Player) = restoreSpeeds(player)

    private suspend fun restoreSpeeds(player: Player) {
        try {
            speedService.restore(player)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Failed to restore speeds for ${player.uniqueId}" }
        }
    }
}
