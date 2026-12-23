package com.projectcitybuild.pcbridge.features.discordbridge

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

internal class DiscordPlayerEventListener(
    private val discordBridge: DiscordBridgeService,
) : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        discordBridge.forwardJoin(player.name, player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        discordBridge.forwardQuit(player.name, player.uniqueId)
    }
}
