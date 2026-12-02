package com.projectcitybuild.pcbridge.features.bans.domain.actions

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID

class UnbanUuidTest {
    private val playerLookup = mock<PlayerLookup>()
    private val localBanStore = mock<LocalBanStore>()
    private val action = UnbanUuid(playerLookup, localBanStore)

    @Test
    fun `creates a versioned unban event using the durable local state`() = runTest {
        val playerUuid = UUID.randomUUID()
        val now = Instant.parse("2026-01-01T00:00:00Z")
        var storedEvent: OutboxEvent? = null
        whenever(playerLookup.findUuid(any())).thenReturn(playerUuid)
        whenever(localBanStore.unbanAndCreateOutboxEvent(any(), any(), any(), any(), any())).thenAnswer { invocation ->
            val eventFactory = invocation.getArgument<(LocalBan) -> OutboxEvent>(4)
            val storedBan = LocalBan(
                eventId = UUID.randomUUID(),
                playerUuid = playerUuid,
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Test",
                additionalInfo = null,
                createdAt = now,
                stateVersion = 2,
                unbannedAt = now,
            )
            storedEvent = eventFactory(storedBan)
            storedBan
        }

        val result = action.unban("Player", null, null)

        assertEquals(2L, result.stateVersion)
        assertTrue(storedEvent?.eventType == "ban.unban")
        assertTrue(storedEvent?.payload?.contains("\"state_version\":2") == true)
        assertTrue(storedEvent?.payload?.contains(playerUuid.toString()) == true)
        verify(localBanStore).unbanAndCreateOutboxEvent(any(), any(), any(), any(), any())
    }

    @Test
    fun `rejects an alias that cannot be resolved`() = runTest {
        whenever(playerLookup.findUuid(any())).thenReturn(null)

        assertThrows<UnbanUuid.PlayerNotFound> {
            action.unban("Unknown", null, null)
        }
    }

    @Test
    fun `rejects a player without an unbanable local state`() = runTest {
        whenever(playerLookup.findUuid(any())).thenReturn(UUID.randomUUID())
        whenever(localBanStore.unbanAndCreateOutboxEvent(any(), any(), any(), any(), any()))
            .thenReturn(null)

        assertThrows<UnbanUuid.PlayerNotBanned> {
            action.unban("Player", null, null)
        }
    }
}
