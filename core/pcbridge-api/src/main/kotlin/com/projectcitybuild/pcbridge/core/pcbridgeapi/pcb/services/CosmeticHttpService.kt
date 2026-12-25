package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCosmeticData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.openapi.MinecraftCosmeticApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.create

class CosmeticHttpService(
    retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    private val api = retrofit.create<MinecraftCosmeticApi>()

    /**
     * Gets all cosmetics that a player can own, in the order of the menu.
     */
    suspend fun all(): List<MinecraftCosmeticData> = withContext(Dispatchers.IO) {
        responseParser.parse { api.serverMinecraftCosmetic() }.cosmetics
    }
}
