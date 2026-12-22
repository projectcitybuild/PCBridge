package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.runBlocking
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class ConnectionLifecycleServiceTest {
    @Test
    fun `ends a connection with the player's current location`() = runBlocking {
        val playerUUID = UUID.randomUUID()
        val connectionRepository = mock<ConnectionRepository>()
        val session = SessionStore()
        val service = createService(connectionRepository, session, mock())
        val player = mock<Player>()
        val location = mock<Location>()
        whenever(player.uniqueId).thenReturn(playerUUID)
        whenever(player.location).thenReturn(location)
        addSession(session, playerUUID)

        service.endConnection(player)

        verify(connectionRepository).end(
            uuid = playerUUID,
            sessionSeconds = 42,
            location = location,
        )
    }

    @Test
    fun `ends active player connections during shutdown`() = runBlocking {
        val playerUUID = UUID.randomUUID()
        val connectionRepository = mock<ConnectionRepository>()
        val server = mock<Server>()
        val session = SessionStore()
        val player = mock<Player>()
        val location = mock<Location>()
        whenever(player.uniqueId).thenReturn(playerUUID)
        whenever(player.location).thenReturn(location)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        addSession(session, playerUUID)
        val service = createService(connectionRepository, session, server)

        service.onShutdown(ShutdownReason.SERVER_STOP)

        verify(connectionRepository).end(
            uuid = playerUUID,
            sessionSeconds = 42,
            location = location,
        )
    }

    @Test
    fun `shutdown ends the other connections when one connection cannot end`() = runBlocking {
        val connectionRepository = mock<ConnectionRepository>()
        val server = mock<Server>()
        val session = SessionStore()
        val location = mock<Location>()
        val players = List(2) {
            val playerUUID = UUID.randomUUID()
            addSession(session, playerUUID)
            mock<Player>().also {
                whenever(it.uniqueId).thenReturn(playerUUID)
                whenever(it.location).thenReturn(location)
            }
        }
        whenever(server.onlinePlayers).thenReturn(players)
        val failure = IllegalStateException("API down")
        whenever(connectionRepository.end(players[0].uniqueId, 42, location)).thenThrow(failure)
        val service = createService(connectionRepository, session, server)

        val thrown = runCatching { service.onShutdown(ShutdownReason.SERVER_STOP) }.exceptionOrNull()

        verify(connectionRepository).end(players[1].uniqueId, 42, location)
        assertEquals(listOf(failure), thrown?.suppressed?.toList())
    }

    @Test
    fun `does not end player connections during an engine swap`() = runBlocking {
        val playerUUID = UUID.randomUUID()
        val connectionRepository = mock<ConnectionRepository>()
        val server = mock<Server>()
        val session = SessionStore()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(playerUUID)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        addSession(session, playerUUID)
        val service = createService(connectionRepository, session, server)

        service.onShutdown(ShutdownReason.ENGINE_SWAP)

        verifyNoInteractions(connectionRepository)
        assertNotNull(session.state.players[playerUUID])
    }

    @Test
    fun `a late quit of the previous connection ends that connection with its own duration`() = runBlocking {
        val playerUUID = UUID.randomUUID()
        val connectionRepository = mock<ConnectionRepository>()
        val session = SessionStore()
        val oldPlayer = mock<Player>()
        val location = mock<Location>()
        whenever(oldPlayer.uniqueId).thenReturn(playerUUID)
        whenever(oldPlayer.entityId).thenReturn(1)
        whenever(oldPlayer.location).thenReturn(location)
        session.mutate {
            it.copy(
                players = mapOf(
                    playerUUID to PlayerSession(
                        synced = PlayerSyncedState.Unavailable,
                        connectedAt = LocalDateTime.parse("2026-11-28T00:00:40"),
                    ),
                ),
                superseded = mapOf(
                    playerUUID to PlayerSession(
                        synced = PlayerSyncedState.Unavailable,
                        connectedAt = LocalDateTime.parse("2026-11-28T00:00:00"),
                        entityId = 1,
                    ),
                ),
            )
        }
        val service = createService(connectionRepository, session, mock<Server>())

        service.endConnection(oldPlayer)

        verify(connectionRepository).end(
            uuid = playerUUID,
            sessionSeconds = 42,
            location = location,
        )
    }

    private fun createService(
        connectionRepository: ConnectionRepository,
        session: SessionStore,
        server: Server,
    ) = ConnectionLifecycleService(
        connectionRepository = connectionRepository,
        session = session,
        time = LocalizedTime(
            Clock.fixed(Instant.parse("2026-11-28T00:00:42Z"), ZoneOffset.UTC),
        ),
        server = server,
    )

    private suspend fun addSession(
        session: SessionStore,
        playerUUID: UUID,
    ) {
        session.mutate { state ->
            state.copy(
                players = state.players + (
                    playerUUID to PlayerSession(
                        synced = PlayerSyncedState.Unavailable,
                        connectedAt = LocalDateTime.parse("2026-11-28T00:00:00"),
                    )
                ),
            )
        }
    }
}
