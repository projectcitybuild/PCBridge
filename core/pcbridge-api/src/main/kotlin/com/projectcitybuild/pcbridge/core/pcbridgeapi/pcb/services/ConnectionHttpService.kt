package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionAuthRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionEndRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionStartRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftOnlinePlayersRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftPlayerStateRequest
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
    ): MinecraftConnectionAuthData = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().connectionAuth(
                ServerMinecraftConnectionAuthRequest(
                    uuid = playerUUID.toString(),
                    ip = ip,
                ),
            )
        }
    }

    /**
     * Gets the same data as [auth], but PCB does not count it as a connection.
     */
    suspend fun state(
        playerUUID: UUID,
        ip: String?,
    ): MinecraftConnectionAuthData = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().playerState(
                ServerMinecraftPlayerStateRequest(
                    uuid = playerUUID.toString(),
                    ip = ip,
                ),
            )
        }
    }

    suspend fun start(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().connectionStart(
                ServerMinecraftConnectionStartRequest(
                    uuid = playerUUID.toString(),
                ),
            )
        }
    }

    /**
     * Reports every player that is online, so that PCB keeps their sessions open
     */
    suspend fun reportOnlinePlayers(playerUUIDs: List<UUID>) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().reportOnlinePlayers(
                ServerMinecraftOnlinePlayersRequest(
                    uuids = playerUUIDs.map { it.toString() },
                ),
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
                ServerMinecraftConnectionEndRequest(
                    uuid = playerUUID.toString(),
                    sessionSeconds = Math.toIntExact(sessionSeconds),
                    worldUuid = worldUUID,
                    x = x,
                    y = y,
                    z = z,
                    pitch = pitch,
                    yaw = yaw,
                ),
            )
        }
    }
}
