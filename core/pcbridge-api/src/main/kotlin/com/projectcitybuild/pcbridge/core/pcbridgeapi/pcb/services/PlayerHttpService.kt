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
    suspend fun setTeleportMode(
        playerUUID: UUID,
        mode: TeleportMode,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().updatePlayer(
                playerUUID = playerUUID.toString(),
                // The API changes only the fields that the request contains.
                player = MinecraftPlayerUpdateRequest(teleportMode = mode),
            )
        }
    }
}
