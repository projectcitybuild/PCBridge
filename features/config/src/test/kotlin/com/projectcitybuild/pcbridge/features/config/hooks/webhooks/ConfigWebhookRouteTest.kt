package com.projectcitybuild.pcbridge.features.config.hooks.webhooks

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ConfigWebhookRouteTest {
    private fun parse(body: String) = ConfigWebhookRoute().parse(JsonParser.parseString(body))

    @Test
    fun `reads the version and values, and uses defaults for the other values`() {
        val config = parse(
            """
            {
                "id": 1,
                "version": 7,
                "config": {"motd": "Hello", "warps": {"items_per_page": 20}},
                "created_at": "2026-11-28T00:00:00.000000Z"
            }
            """.trimIndent(),
        ).config

        assertEquals(7, config.version)
        assertEquals("Hello", config.config.motd)
        assertEquals(20, config.config.warps.itemsPerPage)
        assertEquals("UTC", config.config.localization.timeZone)
    }

    @Test
    fun `refuses a body without a version or config`() {
        listOf("""{"config": {}}""", """{"version": 7}""", "null", "[]").forEach { body ->
            assertThrows<Exception>(body) { parse(body) }
        }
    }
}
