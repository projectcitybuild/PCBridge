package com.projectcitybuild.pcbridge.platform.paper.scheduling

import com.projectcitybuild.pcbridge.core.utils.Cancellable
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.bukkit.plugin.java.JavaPlugin
import java.util.concurrent.RejectedExecutionException
import kotlin.time.Duration
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SpigotTimer(
    plugin: JavaPlugin,
    // The timer cancels its jobs in onDisable, when the plugin is disabled
    // already. Thus the dispatcher must not need an enabled plugin.
    context: CoroutineContext = EnabledPluginDispatcher.async(plugin),
    private val errorTracker: ErrorTracker,
) {
    private val lock = Any()
    private val tasks = mutableMapOf<String, Job>()
    private val shutdownJobs = mutableSetOf<Job>()

    private val scopeJob = SupervisorJob()
    private val scope = CoroutineScope(context + scopeJob)

    // Accessed only while holding lock.
    private var isShutdown = false

    fun scheduleOnce(
        identifier: String,
        delay: Duration,
        work: suspend () -> Unit,
    ): Cancellable {
        require(identifier.isNotBlank()) {
            "identifier must not be blank"
        }
        require(!delay.isNegative()) {
            "delay must not be negative"
        }
        return schedule(identifier) {
            if (delay.isPositive()) {
                delay(delay)
            }
            work()
        }
    }

    fun scheduleRepeating(
        identifier: String,
        delay: Duration = Duration.ZERO,
        repeatingInterval: Duration,
        work: suspend () -> Unit,
    ): Cancellable {
        require(identifier.isNotBlank()) {
            "identifier must not be blank"
        }
        require(!delay.isNegative()) {
            "delay must not be negative"
        }
        require(repeatingInterval.isPositive()) {
            "repeatingInterval must be positive"
        }
        return schedule(identifier) {
            if (delay.isPositive()) {
                delay(delay)
            }
            while (currentCoroutineContext().isActive) {
                try {
                    work()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errorTracker.reportSafely(e)
                    log.e("Error occurred in repeating task '$identifier'", e)
                }
                delay(repeatingInterval)
            }
        }
    }

    private fun schedule(
        identifier: String,
        work: suspend () -> Unit,
    ): Cancellable {
        // Lazy start lets us register the job before its body runs.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            work()
        }
        synchronized(lock) {
            if (isShutdown) {
                job.cancel()
                throw RejectedExecutionException(
                    "Cannot schedule '$identifier': SpigotTimer is already shut down"
                )
            }
            tasks.remove(identifier)?.cancel()
            tasks[identifier] = job
        }

        job.invokeOnCompletion {
            synchronized(lock) {
                if (tasks[identifier] === job) {
                    tasks.remove(identifier)
                }
            }
        }

        job.start()

        return Cancellable {
            cancelJob(identifier, job)
        }
    }

    fun cancel(identifier: String) {
        val job = synchronized(lock) {
            tasks.remove(identifier)
        }
        job?.cancel()
    }

    private fun cancelJob(identifier: String, job: Job) {
        synchronized(lock) {
            if (tasks[identifier] === job) {
                tasks.remove(identifier)
            }
        }
        job.cancel()
    }

    /**
     * Cancels all currently scheduled jobs but allows future scheduling.
     */
    fun cancelAll() {
        val jobs = synchronized(lock) {
            tasks.values.toList().also {
                tasks.clear()
            }
        }

        jobs.forEach { it.cancel() }
    }

    /**
     * Permanently shuts down this timer.
     *
     * Safe to call more than once. Once shutdown starts, new schedules
     * are rejected, including schedules racing with this call.
     */
    fun shutdown() {
        val jobs = synchronized(lock) {
            if (isShutdown) return
            isShutdown = true

            tasks.values.toList().also {
                shutdownJobs.addAll(it)
                tasks.clear()
            }
        }

        jobs.forEach { it.cancel() }
        scope.cancel(
            CancellationException("SpigotTimer is shutting down")
        )
    }

    suspend fun shutdownAndJoin(timeout: Duration = 5.seconds) {
        val jobs = synchronized(lock) {
            if (!isShutdown) {
                isShutdown = true
                shutdownJobs.addAll(tasks.values)
                tasks.clear()
            }
            shutdownJobs.toList()
        }

        jobs.forEach { it.cancel() }
        scope.cancel(CancellationException("SpigotTimer is shutting down"))
        jobs.forEach { job ->
            withTimeoutOrNull(timeout) {
                job.join()
            }
        }
        synchronized(lock) {
            shutdownJobs.removeAll { !it.isActive }
        }
    }

    val isClosed: Boolean
        get() = synchronized(lock) {
            isShutdown
        }
}
