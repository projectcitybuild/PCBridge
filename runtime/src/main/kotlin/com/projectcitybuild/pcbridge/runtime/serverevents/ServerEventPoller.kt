package com.projectcitybuild.pcbridge.runtime.serverevents

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerEventHttpService
import com.projectcitybuild.pcbridge.platform.paper.coroutines.WorkInProgress
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Asks PCB at an interval for the events of this server, and gives each event to
 * its [ServerEventHandler].
 *
 * PCB keeps an event until this service acknowledges it, thus events are not
 * lost in a hot reload, a restart or an outage. The service acknowledges an
 * event after its handler completed.
 */
class ServerEventPoller(
    private val httpService: ServerEventHttpService,
    private val handlers: () -> List<ServerEventHandler>,
    private val errorTracker: ErrorTracker,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val random: Random = Random.Default,
) : BackgroundService {
    // Events need all other services.
    override val stage = StartStage.EXTERNAL_INPUT
    override val priority = 1_000

    private var job: Job? = null

    override suspend fun start(reason: StartReason) {
        val handlersByType = handlers().associateBy { it.type }
        job = CoroutineScope(dispatcher).launch { Polling(handlersByType).run() }
    }

    override suspend fun stop(reason: ShutdownReason) {
        val current = job ?: return
        job = null
        current.cancel()
        // A handler that needs the main thread cannot complete while the server
        // stops, thus do not wait for a long time.
        withTimeoutOrNull(STOP_TIMEOUT) { current.join() }
    }

    private inner class Polling(
        private val handlersByType: Map<ServerEventType, ServerEventHandler>,
    ) {
        /** The events that PCB does not know about yet. */
        private var completedIds = emptyList<Int>()

        /** How many times the handler failed, by the ID of the event. */
        private val failedAttempts = mutableMapOf<Int, Int>()

        private var failedPolls = 0

        suspend fun run() {
            while (true) {
                delay(pollOnce())
            }
        }

        /**
         * @return the time until the next request.
         */
        private suspend fun pollOnce(): Duration {
            val events = try {
                httpService.poll(completedIds)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                failedPolls++
                // Do not report to the error tracker, and log only the first
                // failure: an outage of PCB makes an error for each request.
                if (failedPolls == 1) log.warn { "Could not get events from PCB: ${failure.message}" }
                return retryDelay()
            }
            if (failedPolls > 0) log.info { "PCB sends events again" }
            failedPolls = 0

            completedIds = handleAll(events)
            failedAttempts.keys.retainAll(events.map { it.id }.toSet() - completedIds.toSet())

            // Acknowledge immediately. PCB can also have more events than it
            // sends in one response. Events that failed must wait.
            return if (completedIds.isNotEmpty() && failedAttempts.isEmpty()) Duration.ZERO else INTERVAL
        }

        /**
         * Many servers must not send their requests at the same time when PCB
         * is available again, thus a part of the delay is random.
         */
        private fun retryDelay(): Duration {
            val longest = (INTERVAL * (1 shl failedPolls.coerceAtMost(MAX_DOUBLINGS))).coerceAtMost(MAX_RETRY_DELAY)
            return longest * random.nextDouble(from = 0.5, until = 1.0)
        }

        /**
         * @return the IDs of the events that PCB must not send again.
         */
        private suspend fun handleAll(events: List<MinecraftServerEventData>): List<Int> {
            val permits = Semaphore(MAX_SIMULTANEOUS_HANDLERS)
            return coroutineScope {
                events
                    .groupBy(::repeatKey)
                    .values
                    .map { repeats -> async { permits.withPermit { handle(repeats) } } }
                    .awaitAll()
                    .flatten()
            }
        }

        /**
         * Events with the same key tell about the same change, thus one of them
         * is sufficient. An event with its own data is never a repeat.
         */
        private fun repeatKey(event: MinecraftServerEventData): Any =
            if (event.type == null || event.mail != null) event.id else event.type to event.key

        private suspend fun handle(repeats: List<MinecraftServerEventData>): List<Int> {
            val event = repeats.last()
            val ids = repeats.map { it.id }
            val handler = event.type?.let(handlersByType::get)
            if (handler == null) {
                // PCB can be newer than this version.
                log.warn { "Ignored the event ${event.id} from PCB, because this version does not know its type" }
                return ids
            }
            return try {
                run(handler, event)
                ids
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                onFailure(event, failure, ids)
            }
        }

        private suspend fun run(
            handler: ServerEventHandler,
            event: MinecraftServerEventData,
        ) = WorkInProgress.track {
            serverEventTracer.trace("server_event.${handler.type.value}") {
                withContext(minecraftDispatcher()) { handler.handle(event) }
            }
        }

        private fun onFailure(
            event: MinecraftServerEventData,
            failure: Exception,
            ids: List<Int>,
        ): List<Int> = synchronized(failedAttempts) {
            // The oldest event is in each group of repeats until PCB deletes it.
            val attempts = (failedAttempts[ids.first()] ?: 0) + 1
            failedAttempts[ids.first()] = attempts
            if (attempts == 1) {
                logSync.warn(failure) { "Could not handle the event ${event.id} (${event.type}). It will be tried again" }
            }
            if (attempts < MAX_ATTEMPTS) return emptyList()

            logSync.error(failure) { "Could not handle the event ${event.id} (${event.type}) after $attempts attempts" }
            errorTracker.reportSafely(failure)
            ids
        }
    }

    companion object {
        val INTERVAL = 5.seconds
        val MAX_RETRY_DELAY = 60.seconds

        const val MAX_ATTEMPTS = 20

        private val STOP_TIMEOUT = 2.seconds

        /** Prevents an overflow. The delay is at its maximum before this. */
        private const val MAX_DOUBLINGS = 10

        /** Keeps connections to PCB free for the work of the players. */
        private const val MAX_SIMULTANEOUS_HANDLERS = 3
    }
}
