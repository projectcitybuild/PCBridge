package com.projectcitybuild.pcbridge.features.chatbadge.hooks.decorators

import com.projectcitybuild.pcbridge.features.chatbadge.domain.repositories.ChatBadgeRepository
import com.projectcitybuild.pcbridge.runtime.chat.ChatIconStyler
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSender
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class ChatBadgeDecoratorTest {
    private val badges = HoverEvent.showText(Component.text("Builder"))
    private val star = Component.text("★").hoverEvent(badges)
    private val player = mock<Player>().also { whenever(it.uniqueId).thenReturn(UUID.randomUUID()) }

    private suspend fun decorate(
        hasBadges: Boolean,
        styler: (Component) -> Component?,
    ): Component {
        val repository = mock<ChatBadgeRepository>()
        whenever(repository.getComponent(any())).thenReturn(ChatBadgeRepository.CachedComponent(star, hasBadges))
        val iconStyler = object : ChatIconStyler {
            override fun chatIcon(
                player: Player,
                icon: Component,
            ) = styler(icon)
        }
        return ChatBadgeDecorator(repository) { listOf(iconStyler) }
            .decorate(ChatSender(player, Component.text("Alex")))
            .sourceDisplayName
    }

    private fun Component.plain() = PlainTextComponentSerializer.plainText().serialize(this)

    @Test
    fun `a different icon replaces the star, and keeps the hover text`() = runTest {
        listOf(true, false).forEach { hasBadges ->
            val name = decorate(hasBadges) { Component.text("❤") }

            assertEquals("❤ Alex", name.plain())
            assertEquals(badges, name.children().first().hoverEvent())
        }
    }

    @Test
    fun `without a different icon, only a player with badges has the star`() = runTest {
        assertEquals("★ Alex", decorate(hasBadges = true) { null }.plain())
        assertEquals("Alex", decorate(hasBadges = false) { null }.plain())
    }
}
