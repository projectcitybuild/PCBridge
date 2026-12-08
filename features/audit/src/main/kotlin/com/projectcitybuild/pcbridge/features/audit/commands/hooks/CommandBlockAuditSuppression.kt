package com.projectcitybuild.pcbridge.features.audit.commands.hooks

import java.time.Clock
import java.time.Instant
import java.util.LinkedHashMap
import java.util.Locale
import java.util.PriorityQueue
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class CommandBlockAuditSuppression(
    private val window: Duration = DEFAULT_SUPPRESSION_WINDOW,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val entries = LinkedHashMap<CommandBlockCommandKey, Instant>()
    private val expirations = PriorityQueue<Expiration>()

    init {
        require(window.isPositive()) { "Suppression window must be positive" }
        require(maxEntries > 0) { "Maximum cache entries must be positive" }
    }

    @Synchronized
    internal fun shouldAudit(
        worldUUID: UUID,
        x: Int,
        y: Int,
        z: Int,
        command: SanitizedCommand,
    ): Boolean {
        val now = clock.instant()
        removeExpired(now)

        if (command.wasRedacted || command.root in SECURITY_SENSITIVE_COMMAND_ROOTS) {
            return true
        }

        val key = CommandBlockCommandKey(
            worldUUID = worldUUID,
            x = x,
            y = y,
            z = z,
            commandInput = command.input
                .trim()
                .split(WHITESPACE)
                .joinToString(" ")
                .lowercase(Locale.ROOT),
        )
        if (entries.containsKey(key)) {
            return false
        }

        val expiresAt = now.plusMillis(window.inWholeMilliseconds)
        entries[key] = expiresAt
        expirations += Expiration(expiresAt, key)
        if (entries.size > maxEntries) {
            entries.remove(entries.keys.first())
        }
        compactExpirationsIfNeeded()
        return true
    }

    @Synchronized
    internal fun cacheSize(): Int = entries.size

    private fun removeExpired(now: Instant) {
        while (expirations.peek()?.expiresAt?.let { it <= now } == true) {
            val expiration = expirations.remove()
            if (entries[expiration.key]?.equals(expiration.expiresAt) == true) {
                entries.remove(expiration.key)
            }
        }
    }

    private fun compactExpirationsIfNeeded() {
        if (expirations.size.toLong() <= maxEntries.toLong() * 2) return

        expirations.clear()
        entries.forEach { (key, expiresAt) ->
            expirations += Expiration(expiresAt, key)
        }
    }

    private data class CommandBlockCommandKey(
        val worldUUID: UUID,
        val x: Int,
        val y: Int,
        val z: Int,
        val commandInput: String,
    )

    private data class Expiration(
        val expiresAt: Instant,
        val key: CommandBlockCommandKey,
    ) : Comparable<Expiration> {
        override fun compareTo(other: Expiration): Int = expiresAt.compareTo(other.expiresAt)
    }

    private companion object {
        val DEFAULT_SUPPRESSION_WINDOW: Duration = 60.seconds
        const val DEFAULT_MAX_ENTRIES = 4_096
        val WHITESPACE = Regex("\\s+")

        // Wrapper roots are exempt because their nested command cannot be reliably identified here.
        val SECURITY_SENSITIVE_COMMAND_ROOTS = setOf(
            "ban",
            "ban-ip",
            "deop",
            "execute",
            "function",
            "kick",
            "lp",
            "luckperms",
            "op",
            "permission",
            "permissions",
        )
    }
}
