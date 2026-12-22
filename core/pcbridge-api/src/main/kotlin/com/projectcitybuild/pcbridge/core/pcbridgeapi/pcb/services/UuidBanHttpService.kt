package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class UuidBanHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun createEvent(event: PlayerBanStoreRequest) = withContext(Dispatchers.IO) {
        responseParser
            .parse {
                retrofit.pcb().createUuidBan(event)
            }
    }

    suspend fun get(
        bannedUUID: UUID,
        onlyActiveBans: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        responseParser
            .parse {
                retrofit.pcb().getPlayerBans(
                    playerUUID = bannedUUID.toString(),
                    onlyActiveBans = onlyActiveBans,
                )
            }
    }
}
