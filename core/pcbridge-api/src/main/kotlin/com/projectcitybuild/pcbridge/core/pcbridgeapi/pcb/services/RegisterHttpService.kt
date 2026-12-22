package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftRegisterStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftRegisterUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class RegisterHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun sendCode(
        playerUUID: UUID,
        playerAlias: String,
        email: String,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().sendRegisterCode(
                MinecraftRegisterStoreRequest(
                    email = email,
                    alias = playerAlias,
                    uuid = playerUUID.toString(),
                ),
            )
        }
    }

    suspend fun verifyCode(
        playerUUID: UUID,
        code: String,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().verifyRegisterCode(
                MinecraftRegisterUpdateRequest(
                    uuid = playerUUID.toString(),
                    code = code,
                ),
            )
        }
    }
}
