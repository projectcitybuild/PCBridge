package com.projectcitybuild.pcbridge.features.bans.hooks.middleware

import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.net.InetAddress
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class LocalBanPreAuthorizationCheckTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val uuid = UUID.randomUUID()
    private val ip = InetAddress.getByName("203.0.113.10")
    private val store = mock<LocalBanStore>()
    private val check = LocalBanPreAuthorizationCheck(store, Clock.fixed(now, ZoneOffset.UTC))

    @Test
    fun `denies a player with an active local ban`() = runTest {
        whenever(store.findActiveByUuid(uuid, now)).thenReturn(ban())

        assertInstanceOf(ConnectionResult.Denied::class.java, check.check(uuid, ip))
    }

    @Test
    fun `denies an address with an active local ban`() = runTest {
        whenever(store.findActiveByIp(ip, now)).thenReturn(ban())

        assertInstanceOf(ConnectionResult.Denied::class.java, check.check(uuid, ip))
    }

    @Test
    fun `continues to remote authorization when there is no local ban`() = runTest {
        assertNull(check.check(uuid, ip))
    }

    private fun ban() = LocalBan(
        eventId = UUID.randomUUID(),
        playerUuid = uuid,
        playerAlias = "Player",
        bannerUuid = null,
        bannerAlias = null,
        reason = "Griefing",
        additionalInfo = null,
        createdAt = now,
    )
}
