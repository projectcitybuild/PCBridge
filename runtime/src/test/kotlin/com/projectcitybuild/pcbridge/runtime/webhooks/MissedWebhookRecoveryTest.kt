package com.projectcitybuild.pcbridge.runtime.webhooks

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.core.testsupport.apiRole
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.OpElevation
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class MissedWebhookRecoveryTest {
    private val server = mock<Server>()
    private val session = SessionStore()
    private val connectionRepository = mock<ConnectionRepository>()
    private val remoteConfig = mock<RemoteConfig>()
    private val eventBroadcaster = mock<SpigotEventBroadcaster>()
    private val refreshed = LinkedBlockingQueue<UUID>()
    private val recovery = MissedWebhookRecovery(
        server = server,
        session = session,
        connectionRepository = connectionRepository,
        remoteConfig = remoteConfig,
        eventBroadcaster = eventBroadcaster,
        refreshActions = { listOf(PlayerDataRefreshAction { player, _ -> refreshed.add(player.uniqueId) }) },
        minecraftDispatcher = { Dispatchers.Unconfined },
    )

    private val elevation = OpElevation(
        id = 5,
        playerId = 1,
        reason = "Testing",
        startedAt = Instant.parse("2026-11-28T00:00:00Z"),
        endsAt = Instant.parse("2026-11-28T01:00:00Z"),
    )
    private val connectedAt = LocalDateTime.parse("2026-11-28T00:00:00")

    private fun authorization(vararg roles: String) =
        MinecraftConnectionAuthData(bans = null, player = apiPlayerData(roles = roles.map { apiRole(it) }))

    private fun sessionWith(vararg roles: String): PlayerSession {
        val session = PlayerSession.fromPlayerData(authorization(*roles).player, connectedAt)
        return session.copy(synced = session.syncedValue!!.copy(opElevation = elevation), entityId = 42)
    }

    private suspend fun joinedPlayer(playerSession: PlayerSession): Player {
        val uuid = UUID.randomUUID()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOnline).thenReturn(true)
        session.mutate { it.copy(players = it.players + (uuid to playerSession)) }
        return player
    }

    private fun awaitRefresh(): UUID? = refreshed.poll(5, TimeUnit.SECONDS)

    @Test
    fun `a role change that PCB sent during the swap gets to the session, and the session continues`() = runBlocking {
        val player = joinedPlayer(sessionWith("Member"))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(authorization("Member", "Trusted"))

        recovery.start(StartReason.ENGINE_SWAP)

        assertEquals(player.uniqueId, awaitRefresh())
        val updated = session.state.players.getValue(player.uniqueId)
        assertEquals(sessionWith("Member", "Trusted"), updated)
        val events = argumentCaptor<PlayerStateUpdatedEvent>()
        verify(eventBroadcaster).broadcast(events.capture())
        assertEquals(updated, events.firstValue.state)
    }

    @Test
    fun `a change on this server during the request stays`() = runBlocking {
        val player = joinedPlayer(sessionWith("Member"))
        val uuid = player.uniqueId
        val newer = sessionWith("Member").copy(synced = PlayerSyncedState.Valid())
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        connectionRepository.stub {
            onBlocking { auth(any(), anyOrNull()) } doSuspendableAnswer {
                session.mutate { it.copy(players = mapOf(uuid to newer)) }
                authorization("Trusted")
            }
        }

        recovery.start(StartReason.ENGINE_SWAP)

        assertEquals(uuid, awaitRefresh())
        assertEquals(newer, session.state.players[uuid])
        verify(eventBroadcaster, never()).broadcast(any())
    }

    @Test
    fun `a loadout that PCB does not have yet stays`() = runBlocking {
        val initial = sessionWith("Member")
        val loadout = Loadout(listOf("trail.flame"), changedAt = Instant.parse("2026-11-28T00:00:00Z"))
        val player = joinedPlayer(initial.copy(synced = initial.syncedValue!!.copy(loadout = loadout)))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(authorization("Trusted"))

        recovery.start(StartReason.ENGINE_SWAP)

        assertEquals(player.uniqueId, awaitRefresh())
        val updated = session.state.players.getValue(player.uniqueId).syncedValue!!
        assertEquals(listOf("Trusted"), updated.roles.map { it.name })
        assertEquals(loadout, updated.loadout)
    }

    @Test
    fun `a failure for the configuration or for one player does not prevent the check of the others`() = runBlocking {
        val failing = joinedPlayer(sessionWith("Member"))
        val other = joinedPlayer(sessionWith("Member"))
        whenever(server.onlinePlayers).thenReturn(listOf(failing, other))
        whenever(remoteConfig.refresh()).thenThrow(IllegalStateException("API down"))
        whenever(connectionRepository.auth(eq(failing.uniqueId), anyOrNull())).thenThrow(IllegalStateException("API down"))
        whenever(connectionRepository.auth(eq(other.uniqueId), anyOrNull())).thenReturn(authorization("Member"))

        recovery.start(StartReason.ENGINE_SWAP)

        assertEquals(other.uniqueId, awaitRefresh())
        verify(connectionRepository, timeout(5_000)).auth(eq(failing.uniqueId), anyOrNull())
        Unit
    }

    @Test
    fun `a server start does not get the data again`() = runBlocking {
        recovery.start(StartReason.SERVER_START)

        verifyNoInteractions(server, remoteConfig, connectionRepository)
    }
}
