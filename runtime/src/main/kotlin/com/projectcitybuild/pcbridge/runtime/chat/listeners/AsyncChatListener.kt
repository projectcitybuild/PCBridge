package com.projectcitybuild.pcbridge.runtime.chat.listeners

import com.projectcitybuild.pcbridge.runtime.chat.ChatForwarder
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatDecoratorChain
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatMessage
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSender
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
    private val forwarders: List<ChatForwarder>,
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onChat(event: AsyncChatEvent) {
        val forwarded = AtomicBoolean(false)

        event.renderer(
            ChatRenderer.viewerUnaware { source, sourceDisplayName, message ->
                this@AsyncChatListener.render(
                    source,
                    sourceDisplayName,
                    message,
                    forward = forwarded.compareAndSet(false, true),
                )
            },
        )
    }

    private fun render(
        source: Player,
        sourceDisplayName: Component,
        message: Component,
        forward: Boolean,
    ): Component = runBlocking {
        val chatSender = decorators.pipe(
            ChatSender(source, sourceDisplayName),
        )
        val chatMessage = decorators.pipe(
            ChatMessage(source, message),
        )
        if (forward) {
            val displayName = PlainTextComponentSerializer.plainText().serialize(chatSender.sourceDisplayName)
            val text = PlainTextComponentSerializer.plainText().serialize(chatMessage.message)
            forwarders.forEach { it.forwardChat(displayName, text) }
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
