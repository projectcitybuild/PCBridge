package com.projectcitybuild.pcbridge.runtime.connection.middleware

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import java.util.UUID

class ConnectionMiddlewareChain(
    private val middlewares: MutableList<ConnectionMiddleware> = mutableListOf(),
) {
    fun register(vararg middleware: ConnectionMiddleware) =
        middleware.forEach {
            middlewares.add(it)
        }

    fun clear() = middlewares.clear()

    suspend fun pipe(
        uuid: UUID,
        ip: java.net.InetAddress,
        authorization: MinecraftConnectionAuthData,
    ): ConnectionResult {
        for (middleware in middlewares) {
            val result = middleware.handle(uuid, ip, authorization)
            if (result is ConnectionResult.Denied) {
                return result
            }
        }
        return ConnectionResult.Allowed
    }
}
