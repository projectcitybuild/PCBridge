package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerNicknameChangeStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class MinecraftPlayerNicknameChangeHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun record(
        playerUUID: UUID,
        newNickname: String?,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().recordNicknameChange(
                MinecraftPlayerNicknameChangeStoreRequest(
                    uuid = playerUUID.toString(),
                    newNickname = newNickname,
                ),
            )
        }
    }
}
