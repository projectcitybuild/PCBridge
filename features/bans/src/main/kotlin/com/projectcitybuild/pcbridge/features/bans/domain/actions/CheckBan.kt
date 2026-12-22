package com.projectcitybuild.pcbridge.features.bans.domain.actions

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.isActive
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData

class CheckBan {
    sealed class Ban {
        data class UUID(val value: MinecraftPlayerBanData) : Ban()

        data class IP(val value: GameIPBan) : Ban()
    }

    fun check(authorization: MinecraftConnectionAuthData): Ban? {
        val playerBan = authorization.bans?.uuid
        if (playerBan != null && playerBan.isActive) {
            return Ban.UUID(playerBan)
        }
        val ipBan = authorization.bans?.ip
        if (ipBan != null && ipBan.isActive) {
            return Ban.IP(ipBan)
        }
        return null
    }
}
