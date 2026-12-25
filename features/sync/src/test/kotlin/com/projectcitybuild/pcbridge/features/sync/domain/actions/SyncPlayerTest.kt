package com.projectcitybuild.pcbridge.features.sync.domain.actions

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.toDomain
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class SyncPlayerTest {
    private val playerId = UUID.randomUUID()
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
        whenever(it.entityId).thenReturn(7)
        whenever(it.isOnline).thenReturn(true)
    }
    private val server = mock<Server>()
    private val session = SessionStore()
    private val connectionRepository = mock<ConnectionRepository>()
    private val broadcaster = mock<SpigotEventBroadcaster>()
    private val refreshed = mutableListOf<Pair<Player, MinecraftConnectionAuthData>>()
    private val syncPlayer = SyncPlayer(
        session = session,
        time = LocalizedTime(Clock.systemUTC()),
        connectionRepository = connectionRepository,
        server = server,
        eventBroadcaster = broadcaster,
        refreshActions = { listOf(PlayerDataRefreshAction { player, data -> refreshed += player to data }) },
    )

    @Test
    fun `replaces the roles of the session and tells listeners what changed`() = runTest {
        online(player)
        val previous = existingSession()
        whenever(connectionRepository.state(eq(playerId), anyOrNull())).thenReturn(
            MinecraftConnectionAuthData(bans = null, player = apiPlayerData(roles = listOf(role("staff")))),
        )

        syncPlayer.execute(playerId)

        val updated = session.state.players.getValue(playerId)
        assertEquals(listOf("staff"), updated.syncedValue?.roles?.map { it.name })
        assertEquals(7, updated.entityId, "The session must still belong to the connected player")
        val event = argumentCaptor<Event>()
        verify(broadcaster).broadcast(event.capture())
        val update = event.firstValue as PlayerStateUpdatedEvent
        assertEquals(playerId, update.playerUUID)
        assertEquals(previous, update.prevState)
        assertEquals(updated, update.state)
    }

    @Test
    fun `keeps the current session when the player data cannot be fetched`() = runTest {
        online(player)
        val previous = existingSession()
        whenever(connectionRepository.state(eq(playerId), anyOrNull())).thenAnswer { throw IOException("offline") }

        assertTrue(runCatching { syncPlayer.execute(playerId) }.isFailure)

        assertEquals(previous, session.state.players[playerId])
        verify(broadcaster, never()).broadcast(any<Event>())
    }

    @Test
    fun `does not create a session for a player who is not online`() = runTest {
        online()

        syncPlayer.execute(playerId)

        assertNull(session.state.players[playerId])
        verify(broadcaster, never()).broadcast(any<Event>())
    }

    @Test
    fun `gives a ban to the refresh actions and keeps the session`() = runTest {
        online(player)
        val previous = existingSession()
        val banned = MinecraftConnectionAuthData(bans = null, player = null)
        whenever(connectionRepository.state(eq(playerId), anyOrNull())).thenReturn(banned)

        syncPlayer.execute(playerId)

        assertEquals(listOf(player to banned), refreshed)
        // The features need the session until the player disconnects
        assertEquals(previous, session.state.players[playerId])
        verify(broadcaster, never()).broadcast(any<Event>())
    }

    @Test
    fun `does not create a session for a player who leaves during the request`() = runTest {
        online(player)
        connectionRepository.stub {
            onBlocking { state(any(), anyOrNull()) } doSuspendableAnswer {
                whenever(player.isOnline).thenReturn(false)
                MinecraftConnectionAuthData(bans = null, player = apiPlayerData())
            }
        }

        syncPlayer.execute(playerId)

        assertNull(session.state.players[playerId])
    }

    @Test
    fun `keeps a loadout that PCB does not have yet`() = runTest {
        online(player)
        val loadout = Loadout(listOf("trail.flame"), changedAt = Instant.parse("2026-11-28T00:00:00Z"))
        session.mutate {
            it.copy(
                players = mapOf(
                    playerId to PlayerSession(PlayerSyncedState.Valid(loadout = loadout), LocalDateTime.parse("2024-01-01T00:00:00")),
                ),
            )
        }
        whenever(connectionRepository.state(eq(playerId), anyOrNull())).thenReturn(
            MinecraftConnectionAuthData(bans = null, player = apiPlayerData()),
        )

        syncPlayer.execute(playerId)

        assertEquals(loadout, session.state.players.getValue(playerId).syncedValue?.loadout)
    }

    private fun online(vararg players: Player) {
        whenever(server.onlinePlayers).thenReturn(players.toList())
        players.forEach { whenever(server.getPlayer(it.uniqueId)).thenReturn(it) }
    }

    private suspend fun existingSession(): PlayerSession {
        val existing = PlayerSession(
            synced = PlayerSyncedState.Valid(roles = listOf(role("builder").toDomain())),
            connectedAt = LocalDateTime.parse("2024-01-01T00:00:00"),
            entityId = 7,
        )
        session.mutate { it.copy(players = mapOf(playerId to existing)) }
        return existing
    }

    private fun role(name: String) = MinecraftConnectionRoleData(
        id = name.hashCode(),
        name = name,
        minecraftName = name,
        minecraftHoverText = null,
        minecraftDisplayName = name,
        roleType = "build",
        displayPriority = 1,
    )

    @Test
    fun `keeps the connection time and the AFK state of the session`() = runTest {
        online(player)
        val previous = existingSession().copy(afkStartedAt = Instant.parse("2024-01-01T01:00:00Z"))
        session.mutate { it.copy(players = mapOf(playerId to previous)) }
        whenever(connectionRepository.state(eq(playerId), anyOrNull())).thenReturn(
            MinecraftConnectionAuthData(bans = null, player = apiPlayerData()),
        )

        syncPlayer.execute(playerId)

        val updated = session.state.players.getValue(playerId)
        assertEquals(previous.connectedAt, updated.connectedAt)
        assertEquals(previous.afkStartedAt, updated.afkStartedAt)
    }
}
