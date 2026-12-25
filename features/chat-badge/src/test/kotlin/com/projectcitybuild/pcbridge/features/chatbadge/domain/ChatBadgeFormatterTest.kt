package com.projectcitybuild.pcbridge.features.chatbadge.domain

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerBadge
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChatBadgeFormatterTest {
    private val formatter = ChatBadgeFormatter()
    private val plainTextSerializer = PlainTextComponentSerializer.plainText()

    @Test
    fun `the hover text tells that the player has no badges`() {
        val icon = formatter.format(emptyList(), "<yellow>★</yellow>")

        assertEquals("★", plainTextSerializer.serialize(icon))
        assertEquals(l10n.chatBadge.noBadges, icon.hoverEvent()?.value())
    }

    @Test
    fun `formats the configured icon with badge details in its hover text`() {
        val badges =
            listOf(
                PlayerBadge(displayName = "Builder", unicodeIcon = "◆"),
                PlayerBadge(displayName = "Helper", unicodeIcon = "✦"),
            )

        val result = formatter.format(badges, "<yellow>★</yellow>")

        assertEquals("★", plainTextSerializer.serialize(result))
        val hoverText = requireNotNull(result.hoverEvent()).value() as Component
        assertEquals(
            listOf("◆ Builder", "✦ Helper"),
            plainTextSerializer.serialize(hoverText).lines().takeLast(2),
        )
    }
}
