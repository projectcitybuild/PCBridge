package com.projectcitybuild.pcbridge.features.mail.domain.services

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MailMiniMessageTest {
    @Test
    fun `formats colors and decorations`() {
        val component = MailMiniMessage.parse("<red>Red</red> <bold>Bold</bold>")

        val red = findText(component, "Red")
        val bold = findText(component, "Bold")
        assertEquals(NamedTextColor.RED, red?.color())
        assertEquals(TextDecoration.State.TRUE, bold?.decoration(TextDecoration.BOLD))
    }

    @Test
    fun `shows interactive tags as plain text`() {
        val input = "<click:run_command:'/op Notch'>Click</click> " +
            "<hover:show_text:'x'>Hover</hover> <insert:x>Insert</insert>"

        val component = MailMiniMessage.parse(input)

        assertEquals(input, PlainTextComponentSerializer.plainText().serialize(component))
        assertNull(allComponents(component).firstNotNullOfOrNull { it.clickEvent() ?: it.hoverEvent() ?: it.insertion() })
    }

    private fun findText(
        component: Component,
        text: String,
    ) = allComponents(component).firstOrNull {
        PlainTextComponentSerializer.plainText().serialize(it.children(emptyList())) == text
    }

    private fun allComponents(component: Component): List<Component> = listOf(component) + component.children().flatMap(::allComponents)
}
