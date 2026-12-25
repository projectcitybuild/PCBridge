package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toPaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class HomeHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun all(
        playerUUID: UUID,
        page: Int,
        size: Int,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getHomes(playerUUID.toString(), page, size)
        }.toPaginatedList()
    }

    suspend fun get(
        playerUUID: UUID,
        id: Int,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getHome(playerUUID.toString(), id)
        }
    }

    suspend fun create(
        playerUUID: UUID,
        name: String,
        worldUuid: UUID,
        x: Double,
        y: Double,
        z: Double,
        pitch: Float,
        yaw: Float,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().createHome(
                playerUUID.toString(),
                MinecraftPlayerHomeStoreRequest(
                    name = name,
                    worldUuid = worldUuid,
                    x = x,
                    y = y,
                    z = z,
                    pitch = pitch.toDouble(),
                    yaw = yaw.toDouble(),
                ),
            )
        }
    }

    suspend fun update(
        id: Int,
        playerUUID: UUID,
        name: String,
        worldUuid: UUID,
        x: Double,
        y: Double,
        z: Double,
        pitch: Float,
        yaw: Float,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().updateHome(
                playerUUID.toString(),
                id,
                MinecraftPlayerHomeUpdateRequest(
                    name = name,
                    worldUuid = worldUuid,
                    x = x,
                    y = y,
                    z = z,
                    pitch = pitch.toDouble(),
                    yaw = yaw.toDouble(),
                ),
            )
        }
    }

    suspend fun delete(
        playerUUID: UUID,
        id: Int,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().deleteHome(
                playerUUID = playerUUID.toString(),
                id = id,
            )
        }
    }

    suspend fun names(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getHomeNames(playerUUID.toString())
        }
    }

    suspend fun limit(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getHomeLimit(playerUUID = playerUUID.toString())
        }
    }
}
