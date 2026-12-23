package com.projectcitybuild.pcbridge.features.moderate.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import java.util.logging.Logger

/**
 * Stops the messages of muted players, and writes them to the server log.
 *
 * [logger] must be the logger of the server. The messages can contain personal
 * data, thus they must not go to an external log service.
 */
class MutedPlayerListener(
    private val session: SessionStore,
    private val logger: Logger,
) : Listener {
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onChat(event: AsyncChatEvent) {
        if (!isMuted(event.player)) return

        event.isCancelled = true
        block(event.player, PlainTextComponentSerializer.plainText().serialize(event.message()))
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        if (!isMuted(event.player) || !isMessageCommand(event.message)) return

        event.isCancelled = true
        block(event.player, event.message)
    }

    private fun isMuted(player: Player) = session.state.players[player.uniqueId]?.syncedValue?.player?.muted == true

    private fun isMessageCommand(input: String): Boolean {
        val words = input.removePrefix("/").lowercase().split(' ').filter { it.isNotEmpty() }
        // A command can have a namespace, such as /minecraft:msg
        val root = words.firstOrNull()?.substringAfter(':') ?: return false

        return root in MESSAGE_COMMANDS || (root == "mail" && words.getOrNull(1) == "send")
    }

    private fun block(
        player: Player,
        message: String,
    ) {
        logger.info("[Muted] ${player.name} (${player.uniqueId}): $message")
        player.sendMessage(l10n.moderation.errorYouAreMuted)
    }

    private companion object {
        // Includes the Essentials names, while that plugin is installed
        val MESSAGE_COMMANDS = setOf("msg", "tell", "w", "whisper", "m", "t", "pm", "r", "reply", "me", "teammsg", "tm")
    }
}
