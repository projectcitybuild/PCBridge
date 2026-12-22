package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpAuditStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpElevationGrantRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpElevationRevokeRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class OpElevateHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun grant(
        playerUUID: UUID,
        reason: String,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().opGrant(
                MinecraftOpElevationGrantRequest(
                    uuid = playerUUID.toString(),
                    reason = reason,
                ),
            )
        }
    }

    suspend fun revoke(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().opRevoke(
                MinecraftOpElevationRevokeRequest(
                    uuid = playerUUID.toString(),
                ),
            )
        }
    }

    suspend fun audit(
        command: String,
        actor: MinecraftOpAuditStoreRequest.Actor,
        ip: String,
        meta: String?,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().auditCommandOp(
                MinecraftOpAuditStoreRequest(
                    command = command,
                    actor = actor,
                    ip = ip,
                    meta = meta,
                ),
            )
        }
    }
}
