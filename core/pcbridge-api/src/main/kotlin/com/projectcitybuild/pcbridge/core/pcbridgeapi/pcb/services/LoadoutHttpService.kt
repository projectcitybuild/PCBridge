package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerLoadoutUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.openapi.MinecraftPlayerLoadoutApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.create
import java.time.Instant
import java.util.UUID

class LoadoutHttpService(
    retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    private val api = retrofit.create<MinecraftPlayerLoadoutApi>()

    /**
     * Replaces the loadout of the player. PCB ignores this if it already has a
     * later change.
     */
    suspend fun save(
        playerUUID: UUID,
        cosmeticIds: List<String>,
        changedAt: Instant,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            api.minecraftPlayerLoadoutUpdate(
                playerUUID.toString(),
                MinecraftPlayerLoadoutUpdateRequest(
                    cosmeticIds = cosmeticIds.toSet(),
                    changedAt = changedAt.toString(),
                ),
            )
        }
    }
}
