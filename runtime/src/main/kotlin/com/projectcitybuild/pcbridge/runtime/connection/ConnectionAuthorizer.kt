package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import net.kyori.adventure.text.Component
import java.net.InetAddress
import java.util.UUID

/**
 * Decides if a player can connect: the local checks, then the PCB API, then the
 * connection middleware.
 */
class ConnectionAuthorizer(
    private val connectionRepository: ConnectionRepository,
    private val middlewareChain: ConnectionMiddlewareChain,
    private val preAuthorizationChecks: List<ConnectionPreAuthorizationCheck> = emptyList(),
) {
    suspend fun authorize(
        uuid: UUID,
        ip: InetAddress,
    ): ConnectionDecision {
        val preAuthorization = preAuthorizationChecks.firstNotNullOfOrNull { check ->
            check.check(uuid, ip)
        }
        if (preAuthorization is ConnectionResult.Denied) {
            return ConnectionDecision.Denied(preAuthorization.reason)
        }

        val authorization = connectionRepository.auth(
            uuid = uuid,
            ip = ip,
        )
        return when (val result = middlewareChain.pipe(uuid, ip, authorization)) {
            is ConnectionResult.Denied -> ConnectionDecision.Denied(result.reason)
            is ConnectionResult.Allowed -> ConnectionDecision.Allowed(authorization.player)
        }
    }
}

sealed interface ConnectionDecision {
    data class Allowed(
        val playerData: MinecraftConnectionPlayerData?,
    ) : ConnectionDecision

    data class Denied(
        val reason: Component,
    ) : ConnectionDecision
}
