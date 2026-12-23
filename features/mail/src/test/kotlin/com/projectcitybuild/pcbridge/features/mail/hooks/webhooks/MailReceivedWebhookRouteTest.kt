package com.projectcitybuild.pcbridge.features.mail.hooks.webhooks

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

class MailReceivedWebhookRouteTest {
    private fun parse(body: String) = MailReceivedWebhookRoute().parse(JsonParser.parseString(body))

    @Test
    fun `reads the players, category and sender`() {
        val event = parse(
            """
            {
                "player_uuids": ["069a79f444e94726a5befca90e38aaf5", "853c80ef-3c37-49fd-aa49-938b674adae6"],
                "category": "announcement",
                "sender": "Staff"
            }
            """.trimIndent(),
        )

        assertEquals(
            PlayerMailReceived(
                playerUUIDs = listOf(
                    UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"),
                    UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6"),
                ),
                category = MailCategory.announcement,
                senderName = "Staff",
            ),
            event,
        )
    }

    @Test
    fun `refuses incomplete, unknown or invalid fields`() {
        val player = "069a79f444e94726a5befca90e38aaf5"
        listOf(
            """{"category": "direct", "sender": "Notch"}""",
            """{"player_uuids": [], "category": "direct", "sender": "Notch"}""",
            """{"player_uuids": ["invalid"], "category": "direct", "sender": "Notch"}""",
            """{"player_uuids": ["$player"], "sender": "Notch"}""",
            """{"player_uuids": ["$player"], "category": "unknown", "sender": "Notch"}""",
            """{"player_uuids": ["$player"], "category": "direct"}""",
        ).forEach { body ->
            assertThrows<Exception>(body) { parse(body) }
        }
    }
}
