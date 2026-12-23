package com.projectcitybuild.pcbridge.features.afk

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.afk.domain.services.AfkService
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import kotlin.coroutines.EmptyCoroutineContext

class AfkServiceTest {
    private val uuid = UUID.randomUUID()
    private val server = mock(Server::class.java)
    private val player = mock(Player::class.java)
    private val session = SessionStore()
    private val time = mock(LocalizedTime::class.java)
    private val service = AfkService(
        server = server,
        session = session,
        eventBroadcaster = mock(SpigotEventBroadcaster::class.java),
        localizedTime = time,
        minecraftDispatcher = { EmptyCoroutineContext },
    )
    private val name = Component.text("Alex")
    private val start = Instant.parse("2026-01-01T00:00:00Z")

    @BeforeEach
    fun setUp() = runTest {
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.displayName()).thenReturn(name)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(time.nowInstant()).thenReturn(start)
        session.mutate {
            it.copy(
                players = it.players + (uuid to PlayerSession(PlayerSyncedState.Unavailable, LocalDateTime.now())),
            )
        }
    }

    private val afk get() = session.state.players[uuid]!!.afk

    @Test
    fun `marks a player AFK after exactly the idle timeout`() = runTest {
        service.recordTime(uuid)

        whenever(time.nowInstant()).thenReturn(start.plus(AfkService.IDLE_TIMEOUT).minusMillis(1))
        service.markIdlePlayers()
        assertFalse(afk)

        whenever(time.nowInstant()).thenReturn(start.plus(AfkService.IDLE_TIMEOUT))
        service.markIdlePlayers()
        assertTrue(afk)
        verify(server).broadcast(l10n.afk.nowAfk(name))
    }

    @Test
    fun `activity ends AFK`() = runTest {
        service.toggle(player)
        assertTrue(afk)
        verify(player).isSleepingIgnored = true

        service.onActivity(player)

        assertFalse(afk)
        verify(player).isSleepingIgnored = false
        verify(server).broadcast(l10n.afk.noLongerAfk(name))
    }

    @Test
    fun `announces the player's AFK message without formatting it`() = runTest {
        service.toggle(player, "<red>lunch")

        verify(server).broadcast(l10n.afk.nowAfkWithMessage(name, "<red>lunch"))
    }
}
