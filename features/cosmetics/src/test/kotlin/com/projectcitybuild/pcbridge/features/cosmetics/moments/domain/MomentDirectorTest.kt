package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import com.projectcitybuild.pcbridge.core.testsupport.MutableClock
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID
import kotlin.time.toJavaDuration

class MomentDirectorTest {
    private val start = Instant.parse("2026-05-10T12:00:00Z")
    private val clock = MutableClock(start)
    private val settings = mock<CosmeticSettings>()
    private val played = mutableListOf<List<Player>>()
    private val director = MomentDirector(
        server = mock<Server>(),
        settings = settings,
        shows = Moment.entries.associateWith { MomentShow { played.add(it) } },
        clock = clock,
    )
    private val guest = player(1, showsOthers = true)
    private val quiet = player(2, showsOthers = false)

    private fun player(
        id: Int,
        showsOthers: Boolean,
    ) = mock<Player>().also {
        val uuid = UUID.randomUUID()
        whenever(it.entityId).thenReturn(id)
        whenever(it.uniqueId).thenReturn(uuid)
        whenever(it.isOnline).thenReturn(true)
        whenever(settings.showsOthers(uuid)).thenReturn(showsOthers)
    }

    private fun tick(load: CosmeticLoad = CosmeticLoad.FULL) = director.tick(
        CosmeticFrame(
            0,
            load,
            listOf(guest, quiet).map { FramePlayer(it, Location(null, 0.0, 0.0, 0.0), Movement.IDLE, mock()) },
        ),
    )

    @Test
    fun `only one moment runs, and a new one can start when its time is over`() {
        assertTrue(director.start(Moment.PARTY))

        clock.current = start + Moment.PARTY.duration.toJavaDuration() - java.time.Duration.ofMillis(1)
        assertFalse(director.start(Moment.FIREWORKS))

        clock.current = start + Moment.PARTY.duration.toJavaDuration()
        assertTrue(director.start(Moment.FIREWORKS))
    }

    @Test
    fun `a player who hides effects gets no bar and no effects`() {
        director.start(Moment.PARTY)
        tick()

        assertEquals(listOf(listOf(guest)), played)
        verify(guest).showBossBar(any())
        verify(quiet, never()).showBossBar(any())
    }

    @Test
    fun `the bar goes away at the end, and at a hot reload`() {
        director.start(Moment.PARTY)
        tick()
        clock.current = start + Moment.PARTY.duration.toJavaDuration()
        tick()
        verify(guest).hideBossBar(any<BossBar>())
        assertEquals(1, played.size)

        director.start(Moment.PARTY)
        tick()
        director.stop()
        verify(guest, org.mockito.kotlin.times(2)).hideBossBar(any<BossBar>())
    }

    @Test
    fun `there are no effects when the server is too slow`() {
        director.start(Moment.FIREWORKS)
        tick(CosmeticLoad.PAUSED)

        assertTrue(played.isEmpty())
    }

    @Test
    fun `a crowd shares a firework, and the number of fireworks has a limit`() {
        val world = mock<World>()
        val crowd = List(100) { Location(world, it % 10.0, 64.0, it / 10.0) }
        assertEquals(1, LaunchSites.select(crowd).size)

        val spread = List(100) { Location(world, it * 1000.0, 64.0, 0.0) }
        assertEquals(LaunchSites.LIMIT, LaunchSites.select(spread).size)
    }
}
