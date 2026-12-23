package com.projectcitybuild.pcbridge.features.sync.hooks.webhooks

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

class PlayerSyncWebhookRouteTest {
    private fun parse(body: String) = PlayerSyncWebhookRoute().parse(JsonParser.parseString(body))

    @Test
    fun `reads the player, with or without hyphens`() {
        val expected = PlayerSyncRequested(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"))

        assertEquals(expected, parse("""{"uuid": "069a79f444e94726a5befca90e38aaf5"}"""))
        assertEquals(expected, parse("""{"uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5"}"""))
    }

    @Test
    fun `refuses a body without a valid player`() {
        listOf("""{"uuid": "invalid"}""", "{}", "null", "[]").forEach { body ->
            assertThrows<Exception>(body) { parse(body) }
        }
    }
}
