package com.projectcitybuild.pcbridge.runtime.state.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TeleportModeTest {
    @Test
    fun `each mode is the same after a conversion to the API model and back`() {
        TeleportMode.entries.forEach { mode ->
            assertEquals(mode, apiPlayer(teleportMode = mode.toApi()).toDomain().teleportMode)
        }
    }

    @Test
    fun `an unknown or missing mode needs a request`() {
        listOf<(JsonObject) -> Unit>(
            { it.addProperty("teleport_mode", "unknown") },
            { it.remove("teleport_mode") },
        ).forEach { change ->
            val json = Gson().toJsonTree(apiPlayer()).asJsonObject.also(change)

            val player = Gson().fromJson(json, MinecraftPlayer::class.java)

            assertEquals(TeleportMode.REQUEST, player.toDomain().teleportMode)
        }
    }
}
