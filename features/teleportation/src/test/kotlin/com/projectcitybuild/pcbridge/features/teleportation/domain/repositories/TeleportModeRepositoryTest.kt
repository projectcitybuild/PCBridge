package com.projectcitybuild.pcbridge.features.teleportation.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerBadge
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerProfile
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.TeleportMode as ApiTeleportMode

class TeleportModeRepositoryTest {
    private val playerHttpService = mock<PlayerHttpService>()
    private val session = SessionStore()
    private val repository = TeleportModeRepository(playerHttpService, session)
    private val playerUUID = UUID.randomUUID()

    @Test
    fun `saves the mode in PCB and changes only the mode in the session`() = runTest {
        val before = startSession(
            PlayerSyncedState.Valid(
                player = PlayerProfile(id = 7, connectionFlagged = true),
                badges = listOf(PlayerBadge("Veteran", "*")),
            ),
        )
        assertEquals(TeleportMode.REQUEST, repository.get(playerUUID))

        assertTrue(repository.set(playerUUID, TeleportMode.AUTO))

        verify(playerHttpService).setTeleportMode(playerUUID, ApiTeleportMode.auto)
        assertEquals(TeleportMode.AUTO, repository.get(playerUUID))
        val synced = before.syncedValue!!
        assertEquals(
            before.copy(synced = synced.copy(player = synced.player!!.copy(teleportMode = TeleportMode.AUTO))),
            session.state.players[playerUUID],
        )
    }

    @Test
    fun `keeps the mode when PCB does not save the change`() = runTest {
        startSession(PlayerSyncedState.Valid(player = PlayerProfile(id = 7, teleportMode = TeleportMode.OFF)))
        whenever(playerHttpService.setTeleportMode(any(), any())).thenThrow(IllegalStateException("failure"))

        val result = runCatching { repository.set(playerUUID, TeleportMode.AUTO) }

        assertTrue(result.isFailure)
        assertEquals(TeleportMode.OFF, repository.get(playerUUID))
    }

    @Test
    fun `a player without data needs a request and cannot change the mode`() = runTest {
        assertEquals(TeleportMode.REQUEST, repository.get(playerUUID))
        startSession(PlayerSyncedState.Unavailable)

        assertEquals(TeleportMode.REQUEST, repository.get(playerUUID))
        assertFalse(repository.set(playerUUID, TeleportMode.AUTO))
        verifyNoInteractions(playerHttpService)
    }

    private suspend fun startSession(synced: PlayerSyncedState): PlayerSession {
        val playerSession = PlayerSession(synced, connectedAt = LocalDateTime.parse("2026-01-01T00:00:00"))
        session.mutate { it.copy(players = mapOf(playerUUID to playerSession)) }
        return playerSession
    }
}
