package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Authorization
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.OnlinePlayersRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toDomain
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class ConnectionHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun auth(
        playerUUID: UUID,
        ip: String?,
    ): Authorization = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().connectionAuth(
                uuid = playerUUID.toString(),
                ip = ip,
            )
        }.toDomain()
    }

    suspend fun start(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().connectionStart(uuid = playerUUID.toString())
        }
    }

    /**
     * Reports every player that is online, so that PCB keeps their sessions open
     */
    suspend fun reportOnlinePlayers(playerUUIDs: List<UUID>) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().reportOnlinePlayers(
                OnlinePlayersRequest(uuids = playerUUIDs.map { it.toString() }),
            )
        }
    }

    suspend fun end(
        playerUUID: UUID,
        sessionSeconds: Long,
        worldUUID: UUID,
        x: Double,
        y: Double,
        z: Double,
        pitch: Double,
        yaw: Double,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().connectionEnd(
                uuid = playerUUID.toString(),
                sessionSeconds = sessionSeconds,
                worldUUID = worldUUID.toString(),
                x = x,
                y = y,
                z = z,
                pitch = pitch,
                yaw = yaw,
            )
        }
    }
}
