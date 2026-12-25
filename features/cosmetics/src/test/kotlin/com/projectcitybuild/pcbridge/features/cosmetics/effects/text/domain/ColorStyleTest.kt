package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ColorStyleTest {
    private val gradient = ColorStyle(listOf(0x000000, 0xFFFFFF))

    private fun Component.plain() = PlainTextComponentSerializer.plainText().serialize(this)

    private fun Component.parts(): List<TextComponent> =
        listOfNotNull((this as? TextComponent)?.takeIf { it.content().isNotEmpty() }) + children().flatMap { it.parts() }

    @Test
    fun `a gradient goes from the first color to the last, and keeps the text`() {
        val styled = gradient.apply(Component.text("A😀b"))

        assertEquals("A😀b", styled.plain())
        assertEquals(TextColor.color(0x000000), styled.parts().first().color())
        assertEquals(TextColor.color(0xFFFFFF), styled.parts().last().color())
        assertEquals(listOf("A", "😀", "b"), styled.parts().map { it.content() })
    }

    @Test
    fun `text with one letter or no letters does not cause a failure`() {
        assertEquals("a", gradient.apply(Component.text("a")).plain())
        assertEquals("", gradient.apply(Component.empty()).plain())
    }

    @Test
    fun `a link in a message continues to work, and a color in it stays`() {
        val link = Component.text("pcbmc.co").clickEvent(ClickEvent.openUrl("https://pcbmc.co"))
        val message = Component.text("See ").append(link).append(Component.text("!", NamedTextColor.RED))

        listOf(gradient, ColorStyle(listOf(0x123456))).forEach { style ->
            val styled = style.apply(message)
            assertEquals("See pcbmc.co!", styled.plain())
            assertEquals(ClickEvent.openUrl("https://pcbmc.co"), styled.children().firstNotNullOf { it.clickEvent() })
            assertEquals(NamedTextColor.RED, styled.parts().last().color())
        }
    }

    @Test
    fun `a long message does not become a large packet`() {
        val styled = gradient.apply(Component.text("a".repeat(256)))

        assertEquals("a".repeat(256), styled.plain())
        assertTrue(styled.parts().size <= 24)
    }
}
