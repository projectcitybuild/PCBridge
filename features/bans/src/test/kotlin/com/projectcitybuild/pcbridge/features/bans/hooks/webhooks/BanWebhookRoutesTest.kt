package com.projectcitybuild.pcbridge.features.bans.hooks.webhooks

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class BanWebhookRoutesTest {
    @Test
    fun `reads a player ban with its player, reason and expiry`() {
        val event = UuidBanWebhookRoute().parse(
            JsonParser.parseString(
                """
                {
                    "id": 1,
                    "banned_player": {"player_id": 2, "uuid": "069a79f444e94726a5befca90e38aaf5"},
                    "reason": "griefing",
                    "created_at": "2026-11-28T00:00:00.000000Z",
                    "updated_at": "2026-11-28T00:00:00.000000Z",
                    "expires_at": "2026-12-28T12:30:00.000000Z"
                }
                """.trimIndent(),
            ),
        )

        assertEquals("069a79f444e94726a5befca90e38aaf5", event.bannedPlayer?.uuid)
        assertEquals("griefing", event.ban.reason)
        assertEquals("2026-12-28T12:30:00.000000Z", event.ban.expiresAt)
    }

    @Test
    fun `reads an IP ban with its address and reason`() {
        val ban = IpBanWebhookRoute()
            .parse(
                JsonParser.parseString(
                    """
                    {
                        "id": 1,
                        "ip_address": "192.0.2.1",
                        "banner_player_id": 2,
                        "reason": "griefing",
                        "created_at": "2026-11-28T00:00:00.000000Z",
                        "updated_at": "2026-11-28T00:00:00.000000Z"
                    }
                    """.trimIndent(),
                ),
            ).ban

        assertEquals("192.0.2.1", ban.ipAddress)
        assertEquals("griefing", ban.reason)
    }

    @Test
    fun `refuses a body that is not a ban`() {
        listOf("null", "[]").map(JsonParser::parseString).forEach { body ->
            assertThrows<Exception>("$body") { UuidBanWebhookRoute().parse(body) }
            assertThrows<Exception>("$body") { IpBanWebhookRoute().parse(body) }
        }
    }
}
