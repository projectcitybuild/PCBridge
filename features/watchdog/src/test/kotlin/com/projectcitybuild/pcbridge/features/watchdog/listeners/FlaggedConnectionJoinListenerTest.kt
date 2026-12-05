package com.projectcitybuild.pcbridge.features.watchdog.listeners

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.AlertReporter
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.Session
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID
import java.util.logging.Logger
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Player as PlayerDataModel

class FlaggedConnectionJoinListenerTest {
    private val playerId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000")
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
        whenever(it.name).thenReturn("Player")
    }

    @Test
    fun `reports a flagged player join`() = runTest {
        val reporter = mock<AlertReporter>()
        val listener = listener(session(flagged = true), reporter)

        listener.onPlayerJoin(PlayerJoinEvent(player, Component.empty()))

        val alert = argumentCaptor<WatchdogAlert>()
        verify(reporter).alert(eq(player), alert.capture())
        assertEquals("player.connection_flagged", alert.firstValue.type)
        assertEquals("watchdog.connection_flagged", alert.firstValue.detector)
        assertTrue(alert.firstValue.connectionFlagged)
    }

    @Test
    fun `does not report an unflagged player join`() = runTest {
        val reporter = mock<AlertReporter>()
        val listener = listener(
            session(flagged = false),
            reporter,
        )

        listener.onPlayerJoin(PlayerJoinEvent(player, Component.empty()))

        verify(reporter, never()).alert(eq(player), any())
    }

    private fun session(flagged: Boolean): SessionStore {
        val players = mutableMapOf(
            playerId to PlayerSession.fromPlayerData(
                data = PlayerData(
                    player = PlayerDataModel(
                        id = 1,
                        uuid = playerId.toString(),
                        connectionFlagged = flagged,
                    ),
                ),
                connectedAt = LocalDateTime.now(),
            ),
        )
        return mock<SessionStore>().also { session ->
            whenever(session.state).thenReturn(Session(players = players))
        }
    }

    private fun listener(
        session: SessionStore,
        reporter: AlertReporter,
    ) = FlaggedConnectionJoinListener(
        session = session,
        alertReporter = reporter,
        plugin = mock<JavaPlugin>().also {
            whenever(it.logger).thenReturn(Logger.getLogger("FlaggedConnectionJoinListenerTest"))
        },
        errorTracker = mock<ErrorTracker>(),
    )
}
