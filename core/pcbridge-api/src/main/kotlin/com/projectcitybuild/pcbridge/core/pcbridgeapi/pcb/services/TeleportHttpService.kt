package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toPaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.openapi.MinecraftPlayerTeleportApi
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.openapi.MinecraftPlayerTeleportIngestApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.create
import java.util.UUID

class TeleportHttpService(
    retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    private val historyApi = retrofit.create<MinecraftPlayerTeleportApi>()
    private val ingestApi = retrofit.create<MinecraftPlayerTeleportIngestApi>()

    suspend fun record(request: MinecraftPlayerTeleportIngestStoreRequest) = withContext(Dispatchers.IO) {
        responseParser.parse {
            ingestApi.minecraftPlayerTeleportIngestStore(request)
        }
    }

    /**
     * Gets the teleports of a player on this server. The newest is first.
     */
    suspend fun all(
        playerUUID: UUID,
        page: Int,
        size: Int,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            historyApi.minecraftPlayerTeleportIndex(playerUUID.toString(), page = page, pageSize = size)
        }.toPaginatedList()
    }

    /**
     * @return null if the player does not have a teleport with this ID
     */
    suspend fun get(
        playerUUID: UUID,
        id: UUID,
    ): MinecraftPlayerTeleportData? = withContext(Dispatchers.IO) {
        try {
            responseParser.parse {
                historyApi.minecraftPlayerTeleportShow(playerUUID.toString(), id.toString())
            }
        } catch (_: ResponseParserError.NotFound) {
            null
        }
    }
}
