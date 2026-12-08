package com.projectcitybuild.pcbridge.features.audit.commands.hooks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

class CommandBlockAuditSuppressionTest {
    private val worldUUID = UUID.randomUUID()
    private val clock = MutableClock(Instant.parse("2026-12-01T00:00:00Z"))
    private val suppression = CommandBlockAuditSuppression(clock = clock)

    @Test
    fun `first command execution is audited and identical executions are suppressed`() {
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command("say", "say Hello")))
        assertFalse(suppression.shouldAudit(worldUUID, 1, 2, 3, command("say", " SAY   hello ")))
    }

    @Test
    fun `command is audited again when suppression window expires`() {
        val command = command("say", "say hello")
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command))

        clock.advance(60.seconds)

        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command))
    }

    @Test
    fun `changed command from the same block is audited immediately`() {
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command("say", "say first")))
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command("say", "say second")))
    }

    @Test
    fun `same command from different blocks and worlds is independent`() {
        val command = command("say", "say hello")
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command))
        assertTrue(suppression.shouldAudit(worldUUID, 4, 2, 3, command))
        assertTrue(suppression.shouldAudit(UUID.randomUUID(), 1, 2, 3, command))
    }

    @Test
    fun `security sensitive commands are never suppressed`() {
        listOf("op", "deop", "ban", "ban-ip", "lp", "execute", "function")
            .forEach { root ->
                val command = command(root, "$root target")
                assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command), root)
                assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command), root)
            }
    }

    @Test
    fun `commands with redacted input are never suppressed or cached`() {
        val command = command("login", "login <redacted>", wasRedacted = true)

        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command))
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command))
        assertEquals(0, suppression.cacheSize())
    }

    @Test
    fun `expired entries are removed from the cache`() {
        assertTrue(suppression.shouldAudit(worldUUID, 1, 2, 3, command("say", "say hello")))
        assertEquals(1, suppression.cacheSize())

        clock.advance(60.seconds)
        suppression.shouldAudit(worldUUID, 4, 2, 3, command("say", "say hello"))

        assertEquals(1, suppression.cacheSize())
    }

    @Test
    fun `cache evicts oldest entries when it reaches its size limit`() {
        val boundedSuppression = CommandBlockAuditSuppression(
            maxEntries = 2,
            clock = clock,
        )
        val command = command("say", "say hello")

        assertTrue(boundedSuppression.shouldAudit(worldUUID, 1, 2, 3, command))
        assertTrue(boundedSuppression.shouldAudit(worldUUID, 4, 2, 3, command))
        assertTrue(boundedSuppression.shouldAudit(worldUUID, 7, 2, 3, command))

        assertEquals(2, boundedSuppression.cacheSize())
        assertTrue(boundedSuppression.shouldAudit(worldUUID, 1, 2, 3, command))
    }

    private fun command(
        root: String,
        input: String,
        wasRedacted: Boolean = false,
    ) = SanitizedCommand(root, input, wasRedacted)

    private class MutableClock(
        var current: Instant,
    ) : Clock() {
        override fun instant(): Instant = current

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = this

        fun advance(duration: kotlin.time.Duration) {
            current = current.plusMillis(duration.inWholeMilliseconds)
        }
    }
}
