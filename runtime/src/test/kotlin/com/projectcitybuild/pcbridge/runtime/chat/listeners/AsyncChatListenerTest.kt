package com.projectcitybuild.pcbridge.runtime.chat.listeners

import com.projectcitybuild.pcbridge.runtime.chat.ChatForwarder
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatDecoratorChain
import io.papermc.paper.chat.ChatRenderer
import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class AsyncChatListenerTest {
    @Test
    fun `each forwarder gets a message once as plain text when many players see it`() {
        val first = mutableListOf<Pair<String, String>>()
        val second = mutableListOf<Pair<String, String>>()
        val listener = AsyncChatListener(
            decorators = ChatDecoratorChain(),
            forwarders = listOf(
                ChatForwarder { name, message -> first += name to message },
                ChatForwarder { name, message -> second += name to message },
            ),
        )
        val event = mock<AsyncChatEvent>()
        val source = mock<Player>()

        listener.onChat(event)
        val renderer = argumentCaptor<ChatRenderer>()
        verify(event).renderer(renderer.capture())
        repeat(3) {
            renderer.firstValue.render(
                source,
                Component.text("Player", NamedTextColor.RED),
                Component.text("hello"),
                mock<Player>(),
            )
        }

        assertEquals(listOf("Player" to "hello"), first)
        assertEquals(first, second)
    }
}
