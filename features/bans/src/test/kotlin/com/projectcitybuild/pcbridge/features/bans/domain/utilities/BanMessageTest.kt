package com.projectcitybuild.pcbridge.features.bans.domain.utilities

import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerBan
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BanMessageTest {
    @Test
    fun `shows the ban expiry without an offset`() {
        val ban = apiPlayerBan(reason = "griefing", expiresAt = "2026-12-28T12:30:00.000000Z")

        val message = PlainTextComponentSerializer.plainText().serialize(ban.toMiniMessage())

        assertTrue(message.contains("griefing"), message)
        assertTrue(message.contains("2026-12-28T12:30"), message)
        assertFalse(message.contains("12:30:00.000000Z"), message)
    }
}
