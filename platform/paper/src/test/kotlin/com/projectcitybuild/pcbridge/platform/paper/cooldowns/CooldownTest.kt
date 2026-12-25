package com.projectcitybuild.pcbridge.platform.paper.cooldowns

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class CooldownTest {
    private fun TestScope.timer() = SpigotTimer(
        plugin = mock(),
        context = StandardTestDispatcher(testScheduler),
        errorTracker = mock<ErrorTracker>(),
    )

    @Test
    fun `throttle rejects a second call inside the cooldown`() = runTest {
        val cooldown = Cooldown(timer())

        cooldown.throttle(1.minutes, "rtp")

        assertThrows<CooldownException> { cooldown.throttle(1.minutes, "rtp") }
        assertDoesNotThrow { cooldown.throttle(1.minutes, "other") }
    }

    @Test
    fun `cooldown continues in the next engine with the remaining time`() = runTest {
        val old = Cooldown(timer())
        old.throttle(10.minutes, "player_rtp")
        val state = old.exportState()
        assertNotNull(state)
        val next = Cooldown(timer())

        next.restoreState(state!!)

        val thrown = assertThrows<CooldownException> { next.throttle(10.minutes, "player_rtp") }
        assertTrue(thrown.remainingTime > 9.minutes && thrown.remainingTime <= 10.minutes)

        // The next engine schedules the end of the cooldown for the remaining time.
        advanceTimeBy(10.minutes + 1.seconds)
        runCurrent()
        assertDoesNotThrow { next.throttle(1.seconds, "player_rtp") }
    }

    @Test
    fun `cooldown is not longer because no engine was active for some time`() = runTest {
        val exportedAt = Instant.parse("2026-11-28T00:00:00Z")
        val old = Cooldown(timer(), Clock.fixed(exportedAt, ZoneOffset.UTC))
        old.throttle(10.minutes, "long")
        old.throttle(1.minutes, "short")
        val state = checkNotNull(old.exportState())
        val next = Cooldown(timer(), Clock.fixed(exportedAt.plusSeconds(60), ZoneOffset.UTC))

        next.restoreState(state)

        val thrown = assertThrows<CooldownException> { next.throttle(10.minutes, "long") }
        assertTrue(thrown.remainingTime <= 9.minutes && thrown.remainingTime > 8.minutes)
        assertDoesNotThrow { next.throttle(1.minutes, "short") }
    }

    @Test
    fun `cooldowns of an engine that did not write the export time continue`() = runTest {
        // An older engine made this text. Do not change it.
        val state = """[{"identifier":"player_rtp","durationMillis":600000,"remainingMillis":300000}]"""
        val next = Cooldown(timer())

        next.restoreState(state)

        val thrown = assertThrows<CooldownException> { next.throttle(10.minutes, "player_rtp") }
        assertTrue(thrown.remainingTime <= 5.minutes && thrown.remainingTime > 4.minutes)
    }

    @Test
    fun `expired cooldowns are not exported`() = runTest {
        val cooldown = Cooldown(timer())
        cooldown.throttle(Duration.ZERO, "rtp")

        assertNull(cooldown.exportState())
    }
}
