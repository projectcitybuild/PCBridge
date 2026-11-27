package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.runBlocking
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class EndConnectionListenerTest {
    @Test
    fun `sends the player's quit location when ending the connection`() = runBlocking {
        val playerUUID = UUID.randomUUID()
        val connectionRepository = mock<ConnectionRepository>()
        val session = SessionStore()
        val time = LocalizedTime(
            Clock.fixed(Instant.parse("2026-11-28T00:00:42Z"), ZoneOffset.UTC),
        )
        session.mutate { state ->
            state.copy(
                players = mapOf(
                    playerUUID to PlayerSession(
                        synced = PlayerSyncedState.Unavailable,
                        connectedAt = LocalDateTime.parse("2026-11-28T00:00:00"),
                    ),
                ),
            )
        }
        val player = mock<Player>()
        val event = mock<PlayerQuitEvent>()
        val location = mock<Location>()
        whenever(event.player).thenReturn(player)
        whenever(player.uniqueId).thenReturn(playerUUID)
        whenever(player.location).thenReturn(location)

        val listener = EndConnectionListener(
            connectionRepository = connectionRepository,
            session = session,
            time = time,
            errorTracker = ErrorTracker(mock<SentryProvider>()),
        )

        listener.onPlayerQuit(event)

        verify(connectionRepository).end(
            uuid = playerUUID,
            sessionSeconds = 42,
            location = location,
        )
    }
}
