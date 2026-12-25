package com.projectcitybuild.pcbridge.features.cosmetics.sessions

import com.projectcitybuild.pcbridge.core.testsupport.MutableClock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.time.Duration.Companion.minutes

class TimedSessionsTest {
    @Test
    fun `a session ends at its exact end time`() {
        val start = Instant.parse("2026-05-10T12:00:00Z")
        val clock = MutableClock(start)
        val sessions = TimedSessions<String, Int>(clock)
        sessions.start("a", 1, 1.minutes)

        clock.current = start.plusMillis(59_999)
        assertEquals(emptyMap<String, Int>(), sessions.endExpired())

        clock.current = start.plusSeconds(60)
        assertEquals(mapOf("a" to 1), sessions.endExpired())
        assertEquals(emptyMap<String, Int>(), sessions.endExpired())
    }
}
