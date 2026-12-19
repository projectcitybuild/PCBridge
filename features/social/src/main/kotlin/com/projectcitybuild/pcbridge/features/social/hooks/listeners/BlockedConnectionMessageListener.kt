package com.projectcitybuild.pcbridge.features.social.hooks.listeners

import com.projectcitybuild.pcbridge.features.social.socialTracer
import com.projectcitybuild.pcbridge.runtime.listeners.tracedSync
import com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * Hides join and leave messages between players who have blocked each other.
 *
 * Runs after other listeners have set the message (e.g. onboarding's custom join
 * message). If anyone online needs the message hidden, the message is removed from
 * the event and sent individually to everyone else instead.
 */
class BlockedConnectionMessageListener(
    private val server: Server,
    private val playerBlocks: PlayerBlocks,
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPlayerJoin(event: PlayerJoinEvent) = event.tracedSync(socialTracer, this::class.java) {
        val message = event.joinMessage() ?: return@tracedSync
        if (sendExcludingBlocked(event.player, message)) {
            event.joinMessage(null)
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPlayerQuit(event: PlayerQuitEvent) = event.tracedSync(socialTracer, this::class.java) {
        val message = event.quitMessage() ?: return@tracedSync
        if (sendExcludingBlocked(event.player, message)) {
            event.quitMessage(null)
        }
    }

    /**
     * @return True if the message was sent individually, so the event's broadcast
     * should be cancelled. False if nobody needs it hidden.
     */
    private fun sendExcludingBlocked(
        subject: Player,
        message: Component,
    ): Boolean {
        val others = server.onlinePlayers.filter { it.uniqueId != subject.uniqueId }
        val (hidden, visible) = others.partition {
            playerBlocks.isBlockedBetween(subject.uniqueId, it.uniqueId)
        }
        if (hidden.isEmpty()) {
            return false
        }
        visible.forEach { it.sendMessage(message) }
        subject.sendMessage(message)
        server.consoleSender.sendMessage(message)
        return true
    }
}
