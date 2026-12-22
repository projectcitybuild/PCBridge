package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.isActive
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.isStaff
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OpenApiModelExtensionsTest {
    @Test
    fun `reads the authorization response`() {
        val authorization = authorization(roleType = "Staff")

        assertEquals(true, authorization.player?.player?.connectionFlagged)
        assertEquals("[Admin]", authorization.player?.roles?.single()?.minecraftDisplayName)
    }

    @Test
    fun `only a player with a staff role is staff`() {
        assertEquals(true, authorization(roleType = "Staff").player?.isStaff)
        assertEquals(false, authorization(roleType = "donor").player?.isStaff)
    }

    @Test
    fun `ban is active until it has an unban date`() {
        assertTrue(ban("""{"unbanned_at": null}""").isActive)
        assertFalse(ban("""{"unbanned_at": "2026-11-28T12:30:45.000000Z"}""").isActive)
    }

    private fun ban(json: String) = Gson().fromJson(json, MinecraftPlayerBanData::class.java)

    private fun authorization(roleType: String) = Gson().fromJson(
        """
        {
          "bans": null,
          "player": {
            "roles": [
              {"id": 1, "name": "Admin", "minecraft_display_name": "[Admin]", "role_type": "$roleType"}
            ],
            "badges": [],
            "account": null,
            "player": {
              "id": 7,
              "uuid": "123e4567-e89b-12d3-a456-426614174000",
              "connection_flagged": true
            },
            "elevation": null
          }
        }
        """,
        MinecraftConnectionAuthData::class.java,
    )
}
