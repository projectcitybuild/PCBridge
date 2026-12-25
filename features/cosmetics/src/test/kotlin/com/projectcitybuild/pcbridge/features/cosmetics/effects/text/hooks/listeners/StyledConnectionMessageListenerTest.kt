package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.ConnectionMessageStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class StyledConnectionMessageListenerTest {
    private val wardrobe = mock<Wardrobe>()
    private val listener = StyledConnectionMessageListener(wardrobe)
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.name).thenReturn("<red>Alex")
        whenever(wardrobe.worn(any(), eq(TextSlots.JOIN_MESSAGE)))
            .thenReturn(ConnectionMessageStyle(before = "", after = " has landed", color = 0x6BFF95, nameColor = 0x64D8FF))
    }

    @Test
    fun `replaces the message, and does not run the name as MiniMessage`() {
        val event = PlayerJoinEvent(player, Component.text("Usual message"))

        listener.onPlayerJoin(event)

        assertEquals("<red>Alex has landed", PlainTextComponentSerializer.plainText().serialize(event.joinMessage()!!))
    }

    @Test
    fun `does not announce a player whose message was removed`() {
        val event = PlayerJoinEvent(player, null as Component?)

        listener.onPlayerJoin(event)

        assertNull(event.joinMessage())
    }
}
