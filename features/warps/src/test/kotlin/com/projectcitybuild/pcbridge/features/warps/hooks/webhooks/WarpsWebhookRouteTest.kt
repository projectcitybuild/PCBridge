package com.projectcitybuild.pcbridge.features.warps.hooks.webhooks

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.features.warps.domain.data.WarpName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class WarpsWebhookRouteTest {
    private fun parse(body: String) = WarpsWebhookRoute().parse(JsonParser.parseString(body))

    @Test
    fun `reads the names and IDs of the warps`() {
        assertEquals(
            SyncWarps(listOf(WarpName(1, "Market"), WarpName(2, "Spawn"))),
            parse("""[{"id": 1, "name": "Market"}, {"id": 2, "name": "Spawn"}]"""),
        )
        assertEquals(SyncWarps(emptyList()), parse("[]"))
    }

    @Test
    fun `refuses a body that is not a list`() {
        listOf("{}", "null").forEach { body ->
            assertThrows<Exception>(body) { parse(body) }
        }
    }
}
