package com.projectcitybuild.pcbridge.runtime.state.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDateTime

class PlayerSessionCosmeticsTest {
    @Test
    fun `reads the purchases and the loadout that PCB sends`() {
        val synced = syncedFrom(
            """
            {
                "permission_nodes": [{"node": "pcbridge.build.nightvision", "expires_at": null}],
                "cosmetics": [{"id": "trail.flame", "expires_at": "2026-06-10T22:00:00+10:00"}],
                "loadout": {"cosmetic_ids": ["trail.flame", "pet.cat"], "changed_at": "2026-05-10T11:00:00.123Z"}
            }
            """,
        )

        assertEquals(listOf(PurchasedPermission("pcbridge.build.nightvision")), synced.purchasedPermissions)
        assertEquals(listOf(OwnedCosmetic("trail.flame", Instant.parse("2026-06-10T12:00:00Z"))), synced.cosmetics)
        assertEquals(Loadout(listOf("trail.flame", "pet.cat"), Instant.parse("2026-05-10T11:00:00.123Z")), synced.loadout)
    }

    @Test
    fun `a player can connect when PCB is older and does not send cosmetics`() {
        val synced = syncedFrom("{}")

        assertEquals(emptyList<OwnedCosmetic>(), synced.cosmetics)
        assertNull(synced.loadout)
    }

    private fun syncedFrom(fields: String): PlayerSyncedState.Valid {
        val json = Gson().toJsonTree(apiPlayerData()).asJsonObject
        listOf("cosmetics", "loadout").forEach(json::remove)
        val added: JsonObject = JsonParser.parseString(fields).asJsonObject
        added.entrySet().forEach { (name, value) -> json.add(name, value) }

        val data = Gson().fromJson(json, MinecraftConnectionPlayerData::class.java)
        return PlayerSession.fromPlayerData(data, LocalDateTime.MIN).syncedValue!!
    }
}
