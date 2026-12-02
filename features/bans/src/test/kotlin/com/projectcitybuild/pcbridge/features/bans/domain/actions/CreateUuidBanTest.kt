package com.projectcitybuild.pcbridge.features.bans.domain.actions

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBanAlreadyExists
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID

class CreateUuidBanTest {
    private lateinit var createBan: CreateUuidBan
    private lateinit var playerLookup: PlayerLookup
    private lateinit var localBanStore: LocalBanStore

    @BeforeEach
    fun setUp() {
        playerLookup = mock(PlayerLookup::class.java)
        localBanStore = mock(LocalBanStore::class.java)
        createBan = CreateUuidBan(
            playerLookup = playerLookup,
            localBanStore = localBanStore,
        )
    }

    @Test
    fun `throws if player not found`() = runTest {
        whenever(playerLookup.findUuid(any())).thenReturn(null)

        assertThrows<CreateUuidBan.PlayerNotFound> {
            createBan.create(
                bannedAlias = "banned_alias",
                bannerUuid = UUID.randomUUID(),
                bannerAlias = "banner_alias",
                reason = "reason",
                additionalInfo = "additional_info",
            )
        }
    }

    @Test
    fun `throws if player already has a local ban`() = runTest {
        val uuid = UUID.randomUUID()
        whenever(playerLookup.findUuid(any())).thenReturn(uuid)
        whenever(localBanStore.findActiveByUuid(any(), any())).thenReturn(
            LocalBan(
                eventId = UUID.randomUUID(),
                playerUuid = uuid,
                playerAlias = "banned_alias",
                bannerUuid = null,
                bannerAlias = null,
                reason = "reason",
                additionalInfo = null,
                createdAt = Instant.now(),
            ),
        )

        assertThrows<CreateUuidBan.PlayerAlreadyBanned> {
            createBan.create(
                bannedAlias = "banned_alias",
                bannerUuid = null,
                bannerAlias = null,
                reason = "reason",
                additionalInfo = null,
            )
        }
    }

    @Test
    fun `uses the same event ID for local ban and outbox event`() = runTest {
        val bannedUuid = UUID.randomUUID()
        whenever(playerLookup.findUuid(any())).thenReturn(bannedUuid)
        whenever(localBanStore.findActiveByUuid(any(), any())).thenReturn(null)
        var storedEvent: OutboxEvent? = null
        whenever(localBanStore.createBanAndOutboxEvent(any(), any())).thenAnswer { invocation ->
            val storedBan = invocation.getArgument<LocalBan>(0).copy(stateVersion = 4)
            val eventFactory = invocation.getArgument<(LocalBan) -> OutboxEvent>(1)
            storedEvent = eventFactory(storedBan)
            storedBan
        }

        val result = createBan.create(
            bannedAlias = "banned_alias",
            bannerUuid = UUID.randomUUID(),
            bannerAlias = "banner_alias",
            reason = "reason",
            additionalInfo = "additional_info",
        )

        val banCaptor = argumentCaptor<LocalBan>()
        verify(localBanStore).createBanAndOutboxEvent(banCaptor.capture(), any())
        assertEquals(bannedUuid, result.bannedUuid)
        assertEquals(result.ban.eventId, storedEvent?.id)
        assertEquals(result.eventId, result.ban.eventId)
        assertEquals(4L, result.ban.stateVersion)
        assertTrue(storedEvent?.payload?.contains(result.eventId.toString()) == true)
        assertTrue(storedEvent?.payload?.contains("ban.create") == true)
        assertTrue(storedEvent?.payload?.contains("\"state_version\":4") == true)
    }

    @Test
    fun `handles an active ban detected atomically by the store`() = runTest {
        whenever(playerLookup.findUuid(any())).thenReturn(UUID.randomUUID())
        whenever(localBanStore.findActiveByUuid(any(), any())).thenReturn(null)
        whenever(localBanStore.createBanAndOutboxEvent(any(), any()))
            .thenAnswer { throw LocalBanAlreadyExists() }

        assertThrows<CreateUuidBan.PlayerAlreadyBanned> {
            createBan.create(
                bannedAlias = "banned_alias",
                bannerUuid = null,
                bannerAlias = null,
                reason = "reason",
                additionalInfo = null,
            )
        }
    }
}
