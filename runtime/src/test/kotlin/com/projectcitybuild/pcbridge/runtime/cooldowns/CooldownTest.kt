package com.projectcitybuild.pcbridge.runtime.cooldowns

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
    fun `expired cooldowns are not exported`() = runTest {
        val cooldown = Cooldown(timer())
        cooldown.throttle(Duration.ZERO, "rtp")

        assertNull(cooldown.exportState())
    }
}
