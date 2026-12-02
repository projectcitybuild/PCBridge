package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toDomain
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import java.util.UUID

class UuidBanHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun createEvent(payload: String) = withContext(Dispatchers.IO) {
        responseParser
            .parse {
                retrofit.pcb().createUuidBan(
                    payload.toRequestBody("application/json".toMediaType()),
                )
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
            }.map { it.toDomain() }
    }
}
