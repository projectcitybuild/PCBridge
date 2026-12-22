package com.projectcitybuild.pcbridge.features.pim.domain.services

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerOpElevation
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.OpElevateHttpService
import com.projectcitybuild.pcbridge.features.pim.FakeMinecraftDispatcher
import com.projectcitybuild.pcbridge.features.pim.domain.repositories.OpElevationRepository
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpElevationResumeAction
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpRestoreListener
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

@OptIn(ExperimentalCoroutinesApi::class)
class OpElevationServiceTest {
    private val playerId = UUID.randomUUID()

    // The server keeps the OP flag when a player quits.
    private var isOp = false
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
        whenever(it.name).thenReturn("Steve")
        whenever(it.isOp).thenAnswer { isOp }
        doAnswer { call ->
            isOp = call.getArgument(0)
            null
        }.whenever(it).isOp = any()
    }
    private val server = mock<Server>()
    private val http = mock<OpElevateHttpService>()
    private val session = SessionStore()

    @Test
    fun `op ends when the elevation ends`() = runTest {
        val engine = startEngine()
        join(engine)
        grantsOpFor(60.seconds)

        engine.service.elevate(playerId, "maintenance")
        advanceTimeBy(59.seconds)
        runCurrent()
        assertTrue(isOp)

        advanceTimeBy(1.seconds)
        runCurrent()
        assertFalse(isOp)
        verify(player).sendMessage(l10n.pim.opElevationExpired)
        engine.timer.shutdown()
    }

    @Test
    fun `op is not given when the elevation request fails`() = runTest {
        val engine = startEngine()
        join(engine)
        whenever(http.grant(any(), any())).thenAnswer { throw IOException("offline") }

        assertTrue(runCatching { engine.service.elevate(playerId, "maintenance") }.isFailure)

        assertFalse(isOp)
        engine.timer.shutdown()
    }

    @Test
    fun `a player who joins again gets op only for the remaining time`() = runTest {
        val engine = startEngine()
        join(engine)
        grantsOpFor(60.seconds)
        engine.service.elevate(playerId, "maintenance")

        advanceTimeBy(20.seconds)
        quit(engine)
        advanceTimeBy(20.seconds)
        join(engine)
        assertTrue(isOp)

        advanceTimeBy(20.seconds)
        runCurrent()
        assertFalse(isOp)
        engine.timer.shutdown()
    }

    @Test
    fun `a player whose elevation ended while offline does not keep op`() = runTest {
        val engine = startEngine()
        join(engine)
        grantsOpFor(60.seconds)
        engine.service.elevate(playerId, "maintenance")
        quit(engine)
        advanceTimeBy(61.seconds)
        assertTrue(isOp, "The server still has the player as OP")

        join(engine)

        assertFalse(isOp)
        engine.timer.shutdown()
    }

    @Test
    fun `a player who joins as op without an elevation loses op`() = runTest {
        val engine = startEngine()
        isOp = true

        join(engine)

        assertFalse(isOp)
        engine.timer.shutdown()
    }

    @Test
    fun `op ends on time when a hot reload occurs during the elevation`() = runTest {
        val oldEngine = startEngine()
        join(oldEngine)
        grantsOpFor(60.seconds)
        oldEngine.service.elevate(playerId, "maintenance")
        advanceTimeBy(20.seconds)
        oldEngine.timer.shutdown()

        val nextEngine = startEngine()
        OpElevationResumeAction(nextEngine.service).resume(player)
        advanceTimeBy(39.seconds)
        runCurrent()
        assertTrue(isOp)

        advanceTimeBy(1.seconds)
        runCurrent()
        assertFalse(isOp)
        nextEngine.timer.shutdown()
    }

    @Test
    fun `a new elevation after a manual revoke uses only its own end time`() = runTest {
        val engine = startEngine()
        join(engine)
        grantsOpFor(60.seconds)
        engine.service.elevate(playerId, "first")

        advanceTimeBy(30.seconds)
        engine.service.revoke(playerId)
        assertFalse(isOp)
        verify(http).revoke(playerId)

        engine.service.elevate(playerId, "second")
        advanceTimeBy(59.seconds)
        runCurrent()
        assertTrue(isOp)

        advanceTimeBy(1.seconds)
        runCurrent()
        assertFalse(isOp)
        engine.timer.shutdown()
    }

    @Test
    fun `op still ends on time when a manual revoke fails`() = runTest {
        val engine = startEngine()
        join(engine)
        grantsOpFor(60.seconds)
        engine.service.elevate(playerId, "maintenance")
        whenever(http.revoke(playerId)).thenAnswer { throw IOException("offline") }

        assertTrue(runCatching { engine.service.revoke(playerId) }.isFailure)
        advanceTimeBy(60.seconds)
        runCurrent()

        assertFalse(isOp)
        engine.timer.shutdown()
    }

    private class Engine(
        val service: OpElevationService,
        val timer: SpigotTimer,
    ) {
        val listener = OpRestoreListener(service)
    }

    private suspend fun TestScope.startEngine(): Engine {
        val dispatcher = StandardTestDispatcher(testScheduler)
        FakeMinecraftDispatcher.install(dispatcher)
        if (playerId !in session.state.players) {
            session.mutate { it.copy(players = mapOf(playerId to PlayerSession(PlayerSyncedState.Valid(), LocalDateTime.MIN))) }
        }
        val timer = SpigotTimer(mock(), dispatcher, mock())
        return Engine(
            service = OpElevationService(
                plugin = mock(),
                opElevationRepository = OpElevationRepository(http, session),
                opElevationScheduler = OpElevationScheduler(timer),
                server = server,
                localizedTime = LocalizedTime(virtualClock()),
            ),
            timer = timer,
        )
    }

    private suspend fun TestScope.grantsOpFor(duration: Duration) {
        val clock = virtualClock()
        whenever(http.grant(any(), any())).thenAnswer {
            PlayerOpElevation(
                id = 1,
                playerId = 1,
                reason = "maintenance",
                startedAt = clock.instant().toString(),
                endedAt = clock.instant().plus(duration.toJavaDuration()).toString(),
            )
        }
    }

    private fun join(engine: Engine) {
        whenever(server.getPlayer(playerId)).thenReturn(player)
        val event = mock<PlayerJoinEvent>()
        whenever(event.player).thenReturn(player)
        engine.listener.onPlayerJoin(event)
    }

    private fun quit(engine: Engine) {
        val event = mock<PlayerQuitEvent>()
        whenever(event.player).thenReturn(player)
        engine.listener.onPlayerQuit(event)
        whenever(server.getPlayer(playerId)).thenReturn(null)
    }

    /**
     * A clock that follows the virtual time of the test.
     */
    private fun TestScope.virtualClock() = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = this

        override fun instant(): Instant = Instant.EPOCH.plusMillis(testScheduler.currentTime)
    }
}
