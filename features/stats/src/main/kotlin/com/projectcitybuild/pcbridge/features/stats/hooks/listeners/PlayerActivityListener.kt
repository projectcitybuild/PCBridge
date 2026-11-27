package com.projectcitybuild.pcbridge.features.stats.hooks.listeners

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

class PlayerActivityListener(
    private val statsCollector: StatsCollector,
) : Listener {
    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) = updatePlayer(event.player)

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) = updatePlayer(event.player)

    @EventHandler(ignoreCancelled = true)
    fun onGameModeChange(event: PlayerGameModeChangeEvent) {
        val player = event.player
        statsCollector.updateWorldTime(
            playerUuid = player.uniqueId,
            worldUuid = player.world.uid,
            gameMode = event.newGameMode,
        )
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        statsCollector.stopWorldTime(event.player.uniqueId)
    }

    private fun updatePlayer(player: org.bukkit.entity.Player) {
        statsCollector.updateWorldTime(
            playerUuid = player.uniqueId,
            worldUuid = player.world.uid,
            gameMode = player.gameMode,
        )
    }
}
