package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.TeleportMode
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class PlayerHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun get(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getPlayer(playerUUID = playerUUID.toString())
        }
    }

    suspend fun setFlySpeed(
        playerUUID: UUID,
        speed: Double,
    ) = update(playerUUID, MinecraftPlayerUpdateRequest(flySpeed = speed))

    suspend fun setWalkSpeed(
        playerUUID: UUID,
        speed: Double,
    ) = update(playerUUID, MinecraftPlayerUpdateRequest(walkSpeed = speed))

    suspend fun setMuted(
        playerUUID: UUID,
        muted: Boolean,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().updatePlayer(
                playerUUID = playerUUID.toString(),
                // The API changes only the fields that the request contains.
                player = MinecraftPlayerUpdateRequest(muted = muted),
            )
        }
    }

    suspend fun setTeleportMode(
        playerUUID: UUID,
        mode: TeleportMode,
    ) = update(playerUUID, MinecraftPlayerUpdateRequest(teleportMode = mode))

    // The API changes only the fields that the request contains.
    private suspend fun update(
        playerUUID: UUID,
        request: MinecraftPlayerUpdateRequest,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().updatePlayer(
                playerUUID = playerUUID.toString(),
                player = request,
            )
        }
    }
}
