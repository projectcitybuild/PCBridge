package com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportRequestService
import org.bukkit.Server
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent

class TeleportRequestListener(
    private val server: Server,
    private val requestService: TeleportRequestService,
) : Listener {
    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val leavingId = event.player.uniqueId
        requestService.disconnect(leavingId).forEach { request ->
            val leavingName = request.participants.getValue(leavingId)
            (request.participants.keys - leavingId).forEach { playerId ->
                server.getPlayer(playerId)?.sendMessage(
                    l10n.teleportation.teleportRequestDisconnected(leavingName),
                )
            }
        }
    }
}
