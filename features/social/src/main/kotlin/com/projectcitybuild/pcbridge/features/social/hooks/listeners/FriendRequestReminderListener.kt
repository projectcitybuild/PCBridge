package com.projectcitybuild.pcbridge.features.social.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.social.SocialPermissions
import com.projectcitybuild.pcbridge.features.social.socialTracer
import com.projectcitybuild.pcbridge.runtime.listeners.tracedSync
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Reminds players about friend requests they received while offline.
 */
class FriendRequestReminderListener(
    private val session: SessionStore,
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerJoin(event: PlayerJoinEvent) = event.tracedSync(socialTracer, this::class.java) {
        val player = event.player
        if (!player.hasPermission(SocialPermissions.USE.node)) {
            return@tracedSync
        }
        val count = session.state.players[player.uniqueId]
            ?.syncedValue
            ?.incomingFriendRequests
            ?: 0

        if (count > 0) {
            player.sendMessage(l10n.social.pendingFriendRequestsReminder(count))
        }
    }
}
