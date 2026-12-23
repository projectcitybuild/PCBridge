package com.projectcitybuild.pcbridge.runtime.state.store

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * Saves the changes in [Store] at an interval, thus a crash loses only the
 * changes of the last interval.
 */
class StoreAutosave(
    private val store: Store,
    private val timer: SpigotTimer,
    private val errorTracker: ErrorTracker,
) : BackgroundService {
    override val priority = 50

    private var lastSaveFailed = false

    override suspend fun start(reason: StartReason) {
        timer.scheduleRepeating(
            identifier = TIMER_ID,
            delay = INTERVAL,
            repeatingInterval = INTERVAL,
            work = ::save,
        )
    }

    // The engine stops the timer, and then saves the state one last time. Do
    // not cancel the task here, because the timer does not wait for a task that
    // was cancelled.
    override suspend fun stop(reason: ShutdownReason) = Unit

    suspend fun save() {
        try {
            store.persistIfChanged()
            lastSaveFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The next interval tries again. Report only the first failure,
            // because a full disk makes an error at each interval.
            log.error(e) { "Could not save the Store state" }
            if (!lastSaveFailed) errorTracker.reportSafely(e)
            lastSaveFailed = true
        }
    }

    companion object {
        private const val TIMER_ID = "store:autosave"

        val INTERVAL = 30.seconds
    }
}
