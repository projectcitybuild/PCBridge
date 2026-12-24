package com.projectcitybuild.pcbridge.features.nickname.hooks.listeners

import com.projectcitybuild.pcbridge.features.nickname.domain.repositories.NicknameRepository
import com.projectcitybuild.pcbridge.features.nickname.domain.services.NicknameDisplay
import com.projectcitybuild.pcbridge.features.nickname.nicknameTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

class NicknameListener(
    private val server: Server,
    private val nicknames: NicknameRepository,
    private val display: NicknameDisplay,
) : Listener,
    LateAuthorizationAction {
    // Early, thus the other join listeners see the nickname
    @EventHandler(priority = EventPriority.LOW)
    suspend fun onPlayerJoin(event: PlayerJoinEvent) = event.traced(nicknameTracer, this::class.java) {
        applySaved(event.player)
    }

    override suspend fun onLateAuthorization(player: Player) = applySaved(player)

    @EventHandler
    suspend fun onPlayerStateUpdated(event: PlayerStateUpdatedEvent) = event.traced(nicknameTracer, this::class.java) {
        val previous = event.prevState?.syncedValue?.player?.nickname
        val current = event.state.syncedValue?.player ?: return@traced
        if (previous == current.nickname) return@traced

        val player = server.getPlayer(event.playerUUID) ?: return@traced
        display.apply(player, current.nickname)
    }

    /**
     * Does nothing without a saved nickname, thus a display name that another
     * plugin set is kept.
     */
    private suspend fun applySaved(player: Player) {
        val nickname = nicknames.cached(player.uniqueId) ?: return
        display.apply(player, nickname)
    }
}
