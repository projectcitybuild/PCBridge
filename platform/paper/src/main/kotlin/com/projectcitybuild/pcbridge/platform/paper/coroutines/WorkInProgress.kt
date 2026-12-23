package com.projectcitybuild.pcbridge.platform.paper.coroutines

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * The suspending commands and listeners that run now.
 *
 * A hot reload cancels all coroutines of the old engine. The work can be half
 * complete then: for example, PCB changed its data, but the player gets no
 * answer. Thus the engine waits for this work before it stops.
 *
 * Do not track work that has no short end, or that the next engine continues.
 *
 * Each engine has its own class loader, thus each engine has its own instance.
 */
object WorkInProgress {
    private class Entry(
        val onInterrupted: () -> Unit,
    )

    private val entries = MutableStateFlow(emptySet<Entry>())

    /**
     * @param onInterrupted Runs if the engine stops before [block] completes. The
     * block can still complete after that.
     */
    suspend fun track(
        onInterrupted: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        val entry = Entry(onInterrupted)
        entries.update { it + entry }
        try {
            block()
        } finally {
            entries.update { it - entry }
        }
    }

    /**
     * Waits for the work that is in progress now, but not for work that starts
     * later. After [timeout], it tells the owners of the remaining work.
     *
     * @return the number of commands and listeners that did not complete.
     */
    suspend fun awaitCompletion(timeout: Duration): Int {
        val current = entries.value
        withTimeoutOrNull(timeout) {
            entries.first { latest -> current.none { it in latest } }
        }
        val remaining = current.intersect(entries.value)
        remaining.forEach { it.onInterrupted() }
        return remaining.size
    }
}
