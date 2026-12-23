package com.projectcitybuild.pcbridge.features.bans.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CheckBan
import com.projectcitybuild.pcbridge.features.bans.hooks.middleware.toMessage
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerKickEvent

/**
 * Kicks a player who PCB banned during a hot reload, as [BanWebhookListener]
 * does at all other times.
 */
class BanRefreshAction(
    private val checkBan: CheckBan,
    private val server: Server,
) : PlayerDataRefreshAction {
    override suspend fun onRefreshed(
        player: Player,
        authorization: MinecraftConnectionAuthData,
    ) {
        val ban = checkBan.check(authorization) ?: return
        log.info { "Kicking ${player.uniqueId}, who was banned during a hot reload" }

        val cause = when (ban) {
            is CheckBan.Ban.UUID -> PlayerKickEvent.Cause.BANNED
            is CheckBan.Ban.IP -> PlayerKickEvent.Cause.IP_BANNED
        }
        player.kick(ban.toMessage(), cause)
        server.broadcast(l10n.bans.playerBannedAnnouncement(player.name))
    }
}
