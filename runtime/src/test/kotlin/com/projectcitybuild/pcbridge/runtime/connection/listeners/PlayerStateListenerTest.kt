package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionAuthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionReauthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateDestroyedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeast
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class PlayerStateListenerTest {
    private val uuid = UUID.randomUUID()
    private val session = SessionStore()
    private val clock = MutableTestClock(Instant.parse("2026-11-28T00:00:00Z"))
    private val eventBroadcaster = mock<SpigotEventBroadcaster>()
    private val connectionRepository = mock<ConnectionRepository>()
    private val lateAuthorizations = mutableListOf<PlayerSession?>()
    private val listener = PlayerStateListener(
        session = session,
        time = LocalizedTime(clock),
        eventBroadcaster = eventBroadcaster,
        reauthorizer = ConnectionReauthorizer(
            session = session,
            authorizer = ConnectionAuthorizer(connectionRepository, ConnectionMiddlewareChain()),
            eventBroadcaster = eventBroadcaster,
            errorTracker = mock(),
            minecraftDispatcher = { Dispatchers.Unconfined },
        ),
        errorTracker = mock(),
        lateAuthorizationActions = {
            listOf(LateAuthorizationAction { lateAuthorizations.add(session.state.players[it.uniqueId]) })
        },
    )

    private fun player(entityId: Int): Player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(uuid)
        whenever(it.isOnline).thenReturn(true)
        whenever(it.entityId).thenReturn(entityId)
    }

    private fun joinEvent(player: Player) = mock<PlayerJoinEvent>().also { whenever(it.player).thenReturn(player) }

    private fun quitEvent(player: Player) = mock<PlayerQuitEvent>().also { whenever(it.player).thenReturn(player) }

    private suspend fun connect(at: String) {
        clock.current = Instant.parse(at)
        listener.onConnectionPermitted(ConnectionPermittedEvent(playerData = null, playerUUID = uuid))
    }

    @Test
    fun `a player who joins and quits has a session only while online`() = runBlocking {
        val player = player(entityId = 1)

        connect(at = "2026-11-28T00:00:00Z")
        listener.onPlayerJoin(joinEvent(player))
        assertEquals(1, session.state.players[uuid]?.entityId)
        assertTrue(lateAuthorizations.isEmpty())

        listener.onPlayerQuit(quitEvent(player))

        assertNull(session.state.players[uuid])
        val events = argumentCaptor<Event>()
        verify(eventBroadcaster, atLeast(2)).broadcast(events.capture())
        assertTrue(events.allValues.last() is PlayerStateDestroyedEvent)
    }

    @Test
    fun `a late quit of the previous connection does not remove the session of the new connection`() = runBlocking {
        val oldPlayer = player(entityId = 1)
        val newPlayer = player(entityId = 2)
        connect(at = "2026-11-28T00:00:00Z")
        listener.onPlayerJoin(joinEvent(oldPlayer))

        // The player connects again before the server processed the quit of
        // the previous connection.
        connect(at = "2026-11-28T00:10:00Z")
        listener.onPlayerQuit(quitEvent(oldPlayer))
        listener.onPlayerJoin(joinEvent(newPlayer))

        val current = session.state.players[uuid]
        assertNotNull(current)
        assertEquals(java.time.LocalDateTime.parse("2026-11-28T00:10:00"), current!!.connectedAt)
        assertEquals(2, current.entityId)
        assertTrue(session.state.superseded.isEmpty())
        val events = argumentCaptor<Event>()
        verify(eventBroadcaster, atLeast(1)).broadcast(events.capture())
        assertTrue(events.allValues.none { it is PlayerStateDestroyedEvent })
        assertEquals(2, events.allValues.count { it is PlayerStateCreatedEvent })

        listener.onPlayerQuit(quitEvent(newPlayer))
        assertNull(session.state.players[uuid])
    }

    /**
     * The old engine can authorize a connection after it gave its sessions to
     * the new engine. The other join listeners then run without the session.
     */
    @Test
    fun `a player who joins without a session is authorized again, and then gets the work of a join`() = runBlocking {
        val player = player(entityId = 1)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = null))
        // The server calls the listener for each event.
        whenever(eventBroadcaster.broadcast(any<ConnectionPermittedEvent>())).doSuspendableAnswer {
            listener.onConnectionPermitted(it.getArgument(0))
        }

        listener.onPlayerJoin(joinEvent(player))

        assertEquals(1, session.state.players[uuid]?.entityId)
        assertEquals(listOf(session.state.players[uuid]), lateAuthorizations)
        verify(player, never()).kick(any())
    }

    @Test
    fun `a player who joins without a session is kicked when the authorization fails`() = runBlocking {
        val player = player(entityId = 1)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(IllegalStateException("API down"))

        listener.onPlayerJoin(joinEvent(player))

        verify(player).kick(l10n.connection.errorUnableToAuthConnection)
        assertNull(session.state.players[uuid])
        assertTrue(lateAuthorizations.isEmpty())
    }

    private class MutableTestClock(var current: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: java.time.ZoneId?) = this

        override fun instant() = current
    }
}
