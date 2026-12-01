package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toDomain
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class UuidBanHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun create(
        bannedUUID: UUID,
        bannedAlias: String,
        bannerUUID: UUID?,
        bannerAlias: String?,
        reason: String,
        additionalInfo: String?,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().createUuidBan(
                bannedUUID = bannedUUID.toString(),
                bannedAlias = bannedAlias,
                bannerUUID = bannerUUID?.toString(),
                bannerAlias = bannerAlias,
                reason = reason,
                additionalInfo = additionalInfo,
            )
        }.toDomain()
    }

    suspend fun get(
        bannedUUID: UUID,
        onlyActiveBans: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getPlayerBans(
                playerUUID = bannedUUID.toString(),
                onlyActiveBans = onlyActiveBans,
            )
        }.map { it.toDomain() }
    }
}
