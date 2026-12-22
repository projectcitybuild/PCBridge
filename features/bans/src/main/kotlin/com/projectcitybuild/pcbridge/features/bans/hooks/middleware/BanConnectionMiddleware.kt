package com.projectcitybuild.pcbridge.features.bans.hooks.middleware

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CheckBan
import com.projectcitybuild.pcbridge.features.bans.domain.utilities.toMiniMessage
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddleware
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import java.net.InetAddress
import java.util.UUID

class BanConnectionMiddleware(
    private val checkBan: CheckBan,
) : ConnectionMiddleware {
    override suspend fun handle(
        uuid: UUID,
        ip: InetAddress,
        authorization: MinecraftConnectionAuthData,
    ): ConnectionResult {
        val ban =
            checkBan.check(authorization)
                ?: return ConnectionResult.Allowed

        return ConnectionResult.Denied(reason = ban.toMessage())
    }
}

private fun CheckBan.Ban.toMessage() =
    when (this) {
        is CheckBan.Ban.UUID -> value.toMiniMessage()
        is CheckBan.Ban.IP -> value.toMiniMessage()
    }
