package com.projectcitybuild.pcbridge.features.bans.hooks.middleware

import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.utilities.toMiniMessage
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionPreAuthorizationCheck
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import java.net.InetAddress
import java.time.Clock
import java.util.UUID

class LocalBanPreAuthorizationCheck(
    private val localBanStore: LocalBanStore,
    private val clock: Clock = Clock.systemUTC(),
) : ConnectionPreAuthorizationCheck {
    override suspend fun check(
        uuid: UUID,
        ip: InetAddress,
    ): ConnectionResult? {
        val now = clock.instant()
        val ban = localBanStore.findActiveByUuid(uuid, now)
            ?: localBanStore.findActiveByIp(ip, now)
            ?: return null
        return ConnectionResult.Denied(ban.toMiniMessage())
    }
}
