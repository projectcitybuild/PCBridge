package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateDestroyedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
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
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeast
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class PlayerStateListenerTest {
    private val uuid = UUID.randomUUID()
    private val session = SessionStore()
    private val clock = MutableTestClock(Instant.parse("2026-11-28T00:00:00Z"))
    private val eventBroadcaster = mock<SpigotEventBroadcaster>()
    private val listener = PlayerStateListener(
        session = session,
        time = LocalizedTime(clock),
        eventBroadcaster = eventBroadcaster,
    )

    private fun player(entityId: Int): Player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(uuid)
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

    private class MutableTestClock(var current: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: java.time.ZoneId?) = this

        override fun instant() = current
    }
}
