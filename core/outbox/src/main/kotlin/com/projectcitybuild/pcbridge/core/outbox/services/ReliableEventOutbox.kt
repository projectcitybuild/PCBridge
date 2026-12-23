package com.projectcitybuild.pcbridge.core.outbox.services

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.outbox.data.ImmediateDeliveryResult
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxMetrics
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

class ReliableEventOutbox(
    private val store: OutboxStore,
    private val handlers: Map<String, OutboxEventHandler>,
    private val logger: Logger,
    private val clock: Clock = Clock.systemUTC(),
    private val random: Random = Random.Default,
    private val immediateDeliveryTimeout: Duration = 5.seconds,
    private val leaseDuration: Duration = 30.seconds,
    private val leaseSafetyMargin: Duration = 1.seconds,
    private val pollInterval: Duration = 1.seconds,
    private val batchSize: Int = 50,
) {
    init {
        require(leaseDuration > leaseSafetyMargin) { "leaseDuration must exceed leaseSafetyMargin" }
        require(immediateDeliveryTimeout < leaseDuration) {
            "immediateDeliveryTimeout must be shorter than leaseDuration"
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private var worker: Job? = null
    private var nextMetricsLogAt = clock.instant()

    suspend fun enqueue(event: OutboxEvent) {
        store.enqueue(event)
    }

    suspend fun findById(eventId: UUID): OutboxEvent? = store.findById(eventId)

    suspend fun replayFailed(eventId: UUID): Boolean = store.replayFailed(eventId, clock.instant())

    suspend fun listFailed(limit: Int): List<OutboxEvent> = store.listFailed(limit)

    suspend fun deleteFailed(eventId: UUID): Boolean = store.deleteFailed(eventId)

    suspend fun submitImmediately(event: OutboxEvent): ImmediateDeliveryResult {
        store.enqueue(event)

        val current = store.findById(event.id)
            ?: error("Outbox store did not retain event ${event.id}")

        return when (current.status) {
            OutboxStatus.DELIVERED -> {
                ImmediateDeliveryResult.DELIVERED
            }
            OutboxStatus.FAILED -> {
                ImmediateDeliveryResult.FAILED
            }
            OutboxStatus.PENDING, OutboxStatus.IN_FLIGHT -> {
                withTimeoutOrNull(immediateDeliveryTimeout) {
                    deliver(current.id)
                } ?: ImmediateDeliveryResult.PENDING
            }
        }
    }

    suspend fun start() = lifecycleMutex.withLock {
        if (worker?.isActive == true) return@withLock

        store.recoverExpiredLeases(clock.instant())
        worker = scope.launch {
            while (isActive) {
                try {
                    store.recoverExpiredLeases(clock.instant())
                    logMetricsIfDue()
                    val due = store.findDueEvents(batchSize, clock.instant())
                    due.forEach { event ->
                        try {
                            deliver(event.id)
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (failure: Exception) {
                            logger.log(Level.SEVERE, "Failed to process outbox event ${event.id}", failure)
                        }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (failure: Exception) {
                    logger.log(Level.SEVERE, "Failed to scan the event outbox", failure)
                }
                delay(pollInterval)
            }
        }
    }

    suspend fun stop() = lifecycleMutex.withLock {
        val current = worker.also { worker = null }
        current?.cancelAndJoin()
        scope.coroutineContext[Job]?.cancel()
    }

    private suspend fun deliver(eventId: UUID): ImmediateDeliveryResult {
        val now = clock.instant()
        val leaseToken = store.claim(eventId, now, now.plus(leaseDuration.toJavaDuration()))
        if (leaseToken == null) {
            return when (store.findById(eventId)?.status) {
                OutboxStatus.DELIVERED -> ImmediateDeliveryResult.DELIVERED
                OutboxStatus.FAILED -> ImmediateDeliveryResult.FAILED
                else -> ImmediateDeliveryResult.PENDING
            }
        }

        val event = store.findById(eventId)
            ?: error("Claimed outbox event $eventId no longer exists")
        val handler = handlers[event.eventType]
        if (handler == null) {
            store.markFailed(eventId, leaseToken, "No handler registered for event type '${event.eventType}'")
            return ImmediateDeliveryResult.FAILED
        }
        if (event.payloadVersion !in handler.supportedPayloadVersions) {
            val supportedVersions = handler.supportedPayloadVersions.sorted().joinToString(", ")
            store.markFailed(
                eventId,
                leaseToken,
                "Unsupported payload version ${event.payloadVersion} for event type '${event.eventType}'; " +
                    "supported versions: $supportedVersions",
            )
            return ImmediateDeliveryResult.FAILED
        }

        val delivery = try {
            withTimeoutOrNull(leaseDuration - leaseSafetyMargin) { handler.deliver(event) }
                ?: OutboxDelivery.Retryable("Event delivery timed out")
        } catch (cancellation: CancellationException) {
            // The handler can cause this exception, for example with its own
            // timeout. Only a cancellation of the outbox must stop the worker.
            if (!currentCoroutineContext().isActive) {
                // After a timeout of an immediate delivery, the API possibly
                // still works on the event. Then wait for the lease to expire.
                if (cancellation !is TimeoutCancellationException) releaseInterrupted(event, leaseToken)
                throw cancellation
            }
            OutboxDelivery.Retryable(cancellation.message ?: "Event delivery was cancelled")
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(
                error = failure.message ?: failure.javaClass.simpleName,
            )
        }
        return when (delivery) {
            OutboxDelivery.Delivered -> {
                if (handler.deleteAfterDelivery) {
                    store.deleteDelivered(eventId, leaseToken)
                } else {
                    store.markDelivered(eventId, leaseToken, clock.instant())
                }
                ImmediateDeliveryResult.DELIVERED
            }
            is OutboxDelivery.PermanentFailure -> {
                try {
                    handler.onPermanentFailure(event, delivery.error)
                    store.markFailed(eventId, leaseToken, delivery.error)
                    ImmediateDeliveryResult.FAILED
                } catch (cancellation: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    scheduleRetry(event, leaseToken, cancellation.message ?: "Event failure handling was cancelled")
                } catch (failure: Exception) {
                    scheduleRetry(event, leaseToken, failure.message ?: failure.javaClass.simpleName)
                }
            }
            is OutboxDelivery.Retryable -> {
                scheduleRetry(event, leaseToken, delivery.error, delivery.retryAfter)
            }
        }
    }

    /**
     * Ends the lease of an event whose delivery was cancelled. Without this, the
     * next engine cannot deliver the event until the lease expires.
     */
    private suspend fun releaseInterrupted(
        event: OutboxEvent,
        leaseToken: UUID,
    ) = withContext(NonCancellable) {
        try {
            scheduleRetry(event, leaseToken, "Event delivery was interrupted")
        } catch (failure: Exception) {
            logger.log(Level.WARNING, "Could not release outbox event ${event.id}. It waits for its lease to expire.", failure)
        }
    }

    private suspend fun scheduleRetry(
        event: OutboxEvent,
        leaseToken: UUID,
        error: String,
        retryAfter: Duration? = null,
    ): ImmediateDeliveryResult {
        val attempts = event.attempts + 1
        val delay = retryDelay(attempts, retryAfter)
        store.scheduleRetry(
            eventId = event.id,
            leaseToken = leaseToken,
            attempts = attempts,
            nextAttemptAt = clock.instant().plus(delay.toJavaDuration()),
            error = error,
        )
        return ImmediateDeliveryResult.PENDING
    }

    private suspend fun logMetricsIfDue() {
        val now = clock.instant()
        if (now.isBefore(nextMetricsLogAt)) return

        nextMetricsLogAt = now.plus(METRICS_LOG_INTERVAL)

        val metrics: OutboxMetrics = store.getMetrics()

        val oldestAge = metrics.oldestPendingAt?.let {
            java.time.Duration
                .between(it, now)
                .seconds
                .coerceAtLeast(0)
        }
        val warning = metrics.permanentlyFailedCount > 0 ||
            metrics.pendingCount >= PENDING_WARNING_THRESHOLD ||
            (oldestAge ?: 0) >= OLDEST_PENDING_WARNING_SECONDS

        val level = if (warning) Level.WARNING else Level.FINE

        logger.log(
            level,
            "Outbox metrics: pending=${metrics.pendingCount}, oldest_pending_age_seconds=${oldestAge ?: 0}, " +
                "retries=${metrics.retryCount}, permanently_failed=${metrics.permanentlyFailedCount}, " +
                "last_successful_delivery_at=${metrics.lastSuccessfulDeliveryAt ?: "never"}",
        )
    }

    private fun retryDelay(
        attempts: Int,
        retryAfter: Duration?,
    ): Duration {
        val exponent = (attempts - 1).coerceIn(0, MAX_BACKOFF_EXPONENT)
        val ceiling = (INITIAL_RETRY_DELAY * (1L shl exponent).toDouble()).coerceAtMost(MAX_RETRY_DELAY)
        val jittered = (ceiling.inWholeMilliseconds * random.nextDouble(0.5, 1.0))
            .toLong()
            .coerceAtLeast(1)
        val requested = retryAfter?.inWholeMilliseconds?.coerceAtLeast(0) ?: 0

        return if (retryAfter != null) {
            maxOf(jittered, requested).milliseconds
        } else {
            jittered.milliseconds.coerceAtMost(MAX_RETRY_DELAY)
        }
    }

    private companion object {
        val INITIAL_RETRY_DELAY = 2.seconds
        val MAX_RETRY_DELAY = 60.seconds * 15
        val METRICS_LOG_INTERVAL = 60.seconds.toJavaDuration()
        const val PENDING_WARNING_THRESHOLD = 1_000
        const val OLDEST_PENDING_WARNING_SECONDS = 900L
        const val MAX_BACKOFF_EXPONENT = 16
    }
}
