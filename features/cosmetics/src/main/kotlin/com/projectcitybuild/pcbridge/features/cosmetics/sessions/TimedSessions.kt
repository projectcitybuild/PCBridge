package com.projectcitybuild.pcbridge.features.cosmetics.sessions

import java.time.Clock
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/**
 * Keeps things that stop after a time, for example a photo pose. Each key has a
 * maximum of one session. Use it only on the main thread.
 */
class TimedSessions<K : Any, V : Any>(
    private val clock: Clock = Clock.systemUTC(),
) {
    class Session<V>(
        val value: V,
        val startedAt: Instant,
        val endsAt: Instant,
    )

    private val sessions = mutableMapOf<K, Session<V>>()

    val all: Map<K, Session<V>> get() = sessions.toMap()

    operator fun get(key: K): V? = sessions[key]?.value

    /**
     * Starts a session in place of the previous session of [key].
     *
     * @return the previous value.
     */
    fun start(
        key: K,
        value: V,
        duration: Duration,
    ): V? {
        val now = clock.instant()
        return sessions.put(key, Session(value, now, now + duration.toJavaDuration()))?.value
    }

    fun end(key: K): V? = sessions.remove(key)?.value

    /**
     * Removes the sessions whose time is over, and gets them.
     */
    fun endExpired(): Map<K, V> {
        val now = clock.instant()
        val expired = sessions.filterValues { now >= it.endsAt }.mapValues { it.value.value }
        sessions.keys.removeAll(expired.keys)
        return expired
    }
}
