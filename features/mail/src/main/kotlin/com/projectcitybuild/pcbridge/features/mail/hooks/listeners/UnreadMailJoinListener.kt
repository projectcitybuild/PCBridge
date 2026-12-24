package com.projectcitybuild.pcbridge.features.mail.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import com.projectcitybuild.pcbridge.features.mail.mailTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import kotlinx.coroutines.CancellationException
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Tells the player on join if they have unread mail
 */
class UnreadMailJoinListener(
    private val mailRepository: MailRepository,
) : Listener,
    MissedJoinAction {
    @EventHandler
    suspend fun onPlayerJoin(event: PlayerJoinEvent) = event.traced(mailTracer, this::class.java) {
        tellUnreadCount(event.player)
    }

    override suspend fun onMissedJoin(player: Player) = tellUnreadCount(player)

    private suspend fun tellUnreadCount(player: Player) {
        if (!player.hasPermission(MailPermissions.USE.node)) return

        val unreadCount = try {
            mailRepository.unreadCount(player.uniqueId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Failed to get unread mail count for ${player.uniqueId}" }
            return
        }

        if (unreadCount > 0 && player.isOnline) {
            player.sendMessage(l10n.mail.unreadMailOnJoin(unreadCount))
        }
    }
}
