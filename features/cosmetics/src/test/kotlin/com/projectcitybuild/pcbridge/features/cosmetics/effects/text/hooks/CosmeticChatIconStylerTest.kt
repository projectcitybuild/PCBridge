package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class CosmeticChatIconStylerTest {
    private val star = Component.text("★", NamedTextColor.YELLOW)
    private val heart = Component.text("❤", NamedTextColor.RED)
    private val sky = TextColor.color(0x7CC7FF)
    private val loadouts = mock<Loadouts>()
    private val styler = CosmeticChatIconStyler(loadouts)
    private val player = mock<Player>().also { whenever(it.uniqueId).thenReturn(UUID.randomUUID()) }

    private fun wear(
        icon: Component? = null,
        color: TextColor? = null,
    ) {
        whenever(loadouts.worn(any(), eq(TextSlots.CHAT_ICON))).thenReturn(icon)
        whenever(loadouts.worn(any(), eq(TextSlots.CHAT_ICON_COLOR))).thenReturn(color)
    }

    @Test
    fun `the icon replaces the badge icon, and has its own colors without an icon color`() {
        wear(icon = heart)

        assertEquals(heart, styler.chatIcon(player, star))
    }

    @Test
    fun `the icon color replaces the colors of the icon, or of the badge icon`() {
        wear(icon = heart, color = sky)
        assertEquals(Component.text("❤", sky), styler.chatIcon(player, star))

        wear(color = sky)
        assertEquals(Component.text("★", sky), styler.chatIcon(player, star))
    }

    @Test
    fun `a player who wears neither keeps the badge icon`() {
        wear()

        assertEquals(null, styler.chatIcon(player, star))
    }
}
