package com.projectcitybuild.pcbridge.runtime.chat.listeners

import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatDecoratorChain
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatMessage
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSender
import com.projectcitybuild.pcbridge.runtime.discord.DiscordBridgeService
import com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks
import io.papermc.paper.chat.ChatRenderer
import io.papermc.paper.event.player.AsyncChatEvent
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Only one event listener per plugin can be the designated
 * [ChatRenderer] delegate.
 *
 * Therefore, we'll funnel everything through this listener,
 * but let every feature module have a say by enabling them to
 * register a [ChatMiddleware] that's called as part of a chain
 */
class AsyncChatListener(
    private val decorators: ChatDecoratorChain,
    private val discordBridge: DiscordBridgeService,
    private val playerBlocks: PlayerBlocks,
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onChat(event: AsyncChatEvent) {
        // Players never see chat from someone they've blocked or who has blocked them.
        // The console and Discord still receive every message.
        playerBlocks.removeBlockedViewers(event.player.uniqueId, event.viewers())

        val forwarded = AtomicBoolean(false)

        event.renderer(
            ChatRenderer.viewerUnaware { source, sourceDisplayName, message ->
                this@AsyncChatListener.render(
                    source,
                    sourceDisplayName,
                    message,
                    forwardToDiscord = forwarded.compareAndSet(false, true),
                )
            },
        )
    }

    private fun render(
        source: Player,
        sourceDisplayName: Component,
        message: Component,
        forwardToDiscord: Boolean,
    ): Component = runBlocking {
        val chatSender = decorators.pipe(
            ChatSender(source, sourceDisplayName),
        )
        val chatMessage = decorators.pipe(
            ChatMessage(source, message),
        )
        if (forwardToDiscord) {
            discordBridge.forwardChat(
                displayName = PlainTextComponentSerializer.plainText().serialize(chatSender.sourceDisplayName),
                message = PlainTextComponentSerializer.plainText().serialize(chatMessage.message),
            )
        }
        Component.text().run {
            append(
                chatSender.sourceDisplayName,
                Component.text(": "),
                chatMessage.message,
            )
            build()
        }
    }
}
