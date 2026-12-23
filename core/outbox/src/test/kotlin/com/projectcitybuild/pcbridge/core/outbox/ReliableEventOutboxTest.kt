package com.projectcitybuild.pcbridge.core.outbox

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.outbox.data.ImmediateDeliveryResult
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxMetrics
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ReliableEventOutboxTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val clock = TestClock(now)
    private val store = InMemoryOutboxStore()

    // Immediate delivery

    @Test
    fun `immediate delivery leases the event while the handler runs, then marks it delivered`() = runTest {
        val event = event()
        var statusDuringDelivery: OutboxStatus? = null
        val outbox = outbox {
            statusDuringDelivery = store.findById(it.id)?.status
            OutboxDelivery.Delivered
        }

        assertEquals(ImmediateDeliveryResult.DELIVERED, outbox.submitImmediately(event))
        assertEquals(OutboxStatus.IN_FLIGHT, statusDuringDelivery)
        assertEquals(OutboxStatus.DELIVERED, status(event))
    }

    @Test
    fun `submitting a delivered event again does not deliver it twice`() = runTest {
        val event = event()
        val deliveries = mutableListOf<UUID>()
        val outbox = outbox {
            deliveries += it.id
            OutboxDelivery.Delivered
        }

        outbox.submitImmediately(event)

        assertEquals(ImmediateDeliveryResult.DELIVERED, outbox.submitImmediately(event))
        assertEquals(listOf(event.id), deliveries)
    }

    @Test
    fun `simultaneous immediate submissions do not deliver an event twice`() = runTest {
        val event = event()
        val enteredHandler = CompletableDeferred<Unit>()
        val allowDelivery = CompletableDeferred<Unit>()
        val deliveries = mutableListOf<UUID>()
        val outbox = outbox {
            deliveries += it.id
            enteredHandler.complete(Unit)
            allowDelivery.await()
            OutboxDelivery.Delivered
        }
        val firstSubmission = async { outbox.submitImmediately(event) }
        enteredHandler.await()

        assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))
        allowDelivery.complete(Unit)

        assertEquals(ImmediateDeliveryResult.DELIVERED, firstSubmission.await())
        assertEquals(listOf(event.id), deliveries)
    }

    @Test
    fun `slow immediate delivery reports pending and is delivered again after its lease expires`() = runBlocking {
        val event = event()
        val apiIsSlow = AtomicBoolean(true)
        val outbox = outbox(immediateDeliveryTimeout = 10.milliseconds) {
            if (apiIsSlow.get()) awaitCancellation()
            OutboxDelivery.Delivered
        }

        assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))

        apiIsSlow.set(false)
        clock.advance(LEASE.toMillis())
        whileRunning(outbox) { awaitStatus(event, OutboxStatus.DELIVERED) }
    }

    // Failure handling

    @Test
    fun `transient failure keeps the event and waits at least as long as the server requested`() = runTest {
        val event = event()
        val outbox = outbox { OutboxDelivery.Retryable("temporary outage", retryAfter = 30.minutes) }

        assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))

        val retried = store.findById(event.id)!!
        assertEquals(OutboxStatus.PENDING, retried.status)
        assertEquals(1, retried.attempts)
        assertEquals(now.plusSeconds(30 * 60), retried.nextAttemptAt)
        assertEquals("temporary outage", retried.lastError)
    }

    @Test
    fun `retry delay grows with each attempt up to a limit`() = runTest {
        val outbox = outbox { OutboxDelivery.Retryable("outage") }

        // Jitter selects a delay between half of the backoff and the full backoff.
        mapOf(
            0 to 2L,
            1 to 4L,
            4 to 32L,
            9 to MAX_BACKOFF_SECONDS,
            500 to MAX_BACKOFF_SECONDS,
        ).forEach { (previousAttempts, backoffSeconds) ->
            val event = event().copy(attempts = previousAttempts)
            outbox.submitImmediately(event)

            val delay = Duration.between(now, store.findById(event.id)!!.nextAttemptAt)
            assertTrue(
                delay in Duration.ofSeconds(backoffSeconds).dividedBy(2)..Duration.ofSeconds(backoffSeconds),
                "Delay after $previousAttempts previous attempts was $delay",
            )
        }
    }

    @Test
    fun `short retry request from the server does not bypass the backoff or its limit`() = runTest {
        val event = event().copy(attempts = 20)
        val outbox = outbox { OutboxDelivery.Retryable("outage", retryAfter = 0.seconds) }

        outbox.submitImmediately(event)

        val delay = Duration.between(now, store.findById(event.id)!!.nextAttemptAt)
        assertTrue(
            delay in Duration.ofSeconds(MAX_BACKOFF_SECONDS / 2)..Duration.ofSeconds(MAX_BACKOFF_SECONDS),
            "Delay was $delay",
        )
    }

    @Test
    fun `permanent failure is reported, kept, and delivered after a replay`() = runTest {
        val event = event()
        val reportedFailures = mutableListOf<String>()
        var result: OutboxDelivery = OutboxDelivery.PermanentFailure("rejected")
        val outbox = outbox(onPermanentFailure = { reportedFailures += it }) { result }

        assertEquals(ImmediateDeliveryResult.FAILED, outbox.submitImmediately(event))
        assertEquals(listOf("rejected"), reportedFailures)
        assertEquals(listOf(event.id), outbox.listFailed(10).map { it.id })
        assertEquals(ImmediateDeliveryResult.FAILED, outbox.submitImmediately(event))

        result = OutboxDelivery.Delivered
        assertTrue(outbox.replayFailed(event.id))
        assertEquals(ImmediateDeliveryResult.DELIVERED, outbox.submitImmediately(event))
        assertFalse(outbox.replayFailed(event.id))
    }

    @Test
    fun `event is retried when its permanent failure cannot be recorded by the handler`() = runTest {
        val event = event()
        val outbox = outbox(onPermanentFailure = { error("database is locked") }) {
            OutboxDelivery.PermanentFailure("rejected")
        }

        assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))
        assertEquals(OutboxStatus.PENDING, status(event))
    }

    @Test
    fun `event that no handler can process is kept as failed`() = runTest {
        val unknownType = event().copy(eventType = "removed.event")
        val unknownVersion = event().copy(payloadVersion = 2)
        val outbox = outbox { error("The handler must not receive this event") }

        listOf(unknownType, unknownVersion).forEach { event ->
            assertEquals(ImmediateDeliveryResult.FAILED, outbox.submitImmediately(event))
            assertEquals(OutboxStatus.FAILED, status(event))
        }
    }

    // Background worker

    @Test
    fun `worker delivers events that are enqueued before and after it starts`() = runBlocking {
        val before = event()
        val after = event()
        val outbox = outbox { OutboxDelivery.Delivered }
        outbox.enqueue(before)

        whileRunning(outbox) {
            awaitStatus(before, OutboxStatus.DELIVERED)
            outbox.enqueue(after)
            awaitStatus(after, OutboxStatus.DELIVERED)
        }
    }

    @Test
    fun `worker does not deliver an event before it is due`() = runBlocking {
        val later = event().copy(nextAttemptAt = now.plusSeconds(60))
        val due = event()
        val outbox = outbox { OutboxDelivery.Delivered }
        outbox.enqueue(later)
        outbox.enqueue(due)

        whileRunning(outbox) {
            awaitStatus(due, OutboxStatus.DELIVERED)
            assertEquals(OutboxStatus.PENDING, status(later))

            clock.advance(60_000)
            awaitStatus(later, OutboxStatus.DELIVERED)
        }
    }

    @Test
    fun `handler exception schedules a retry and does not block other events`() = runBlocking {
        val broken = event().copy(nextAttemptAt = now.minusSeconds(1))
        val healthy = event()
        val outbox = outbox {
            if (it.id == broken.id) error("handler bug")
            OutboxDelivery.Delivered
        }
        outbox.enqueue(broken)
        outbox.enqueue(healthy)

        whileRunning(outbox) { awaitStatus(healthy, OutboxStatus.DELIVERED) }

        val retried = store.findById(broken.id)!!
        assertEquals(OutboxStatus.PENDING, retried.status)
        assertEquals("handler bug", retried.lastError)
        assertTrue(retried.nextAttemptAt > now)
    }

    @Test
    fun `handler that never completes is retried and does not block other events`() = runBlocking {
        val stuck = event().copy(nextAttemptAt = now.minusSeconds(1))
        val healthy = event()
        val outbox = outbox(
            immediateDeliveryTimeout = 1.milliseconds,
            leaseDuration = 100.milliseconds,
            leaseSafetyMargin = 50.milliseconds,
        ) {
            if (it.id == stuck.id) awaitCancellation()
            OutboxDelivery.Delivered
        }
        outbox.enqueue(stuck)
        outbox.enqueue(healthy)

        whileRunning(outbox) { awaitStatus(healthy, OutboxStatus.DELIVERED) }

        assertEquals(OutboxStatus.PENDING, status(stuck))
        assertEquals(1, store.findById(stuck.id)!!.attempts)
    }

    @Test
    fun `timeout inside a handler schedules a retry and does not stop the worker`() = runBlocking {
        val timedOut = event().copy(nextAttemptAt = now.minusSeconds(1))
        val healthy = event()
        val outbox = outbox {
            if (it.id == timedOut.id) withTimeout(1.milliseconds) { awaitCancellation() }
            OutboxDelivery.Delivered
        }
        outbox.enqueue(timedOut)
        outbox.enqueue(healthy)

        whileRunning(outbox) { awaitStatus(healthy, OutboxStatus.DELIVERED) }

        assertEquals(OutboxStatus.PENDING, status(timedOut))
        assertEquals(1, store.findById(timedOut.id)!!.attempts)
    }

    @Test
    fun `timeout while a permanent failure is recorded does not stop the worker`() = runBlocking {
        val rejected = event().copy(nextAttemptAt = now.minusSeconds(1))
        val healthy = event()
        val outbox = outbox(
            onPermanentFailure = { runBlocking { withTimeout(1.milliseconds) { awaitCancellation() } } },
        ) {
            if (it.id == rejected.id) OutboxDelivery.PermanentFailure("rejected") else OutboxDelivery.Delivered
        }
        outbox.enqueue(rejected)
        outbox.enqueue(healthy)

        whileRunning(outbox) { awaitStatus(healthy, OutboxStatus.DELIVERED) }

        assertEquals(OutboxStatus.PENDING, status(rejected))
    }

    @Test
    fun `worker continues after the store fails temporarily`() = runBlocking {
        val event = event()
        val outbox = outbox { OutboxDelivery.Delivered }
        outbox.enqueue(event)
        store.failNextScan.set(true)

        whileRunning(outbox) { awaitStatus(event, OutboxStatus.DELIVERED) }

        assertFalse(store.failNextScan.get())
    }

    @Test
    fun `event leased by another owner is only delivered after the lease expires`() = runBlocking {
        val leased = event()
        val available = event()
        store.enqueue(leased)
        store.claim(leased.id, now, now.plus(LEASE))
        store.enqueue(available)

        whileRunning(outbox { OutboxDelivery.Delivered }) {
            awaitStatus(available, OutboxStatus.DELIVERED)
            assertEquals(OutboxStatus.IN_FLIGHT, status(leased))

            clock.advance(LEASE.toMillis())
            awaitStatus(leased, OutboxStatus.DELIVERED)
        }
    }

    @Test
    fun `shutdown stops an active delivery and the next instance delivers the event before the lease expires`() = runBlocking {
        val event = event()
        val enteredHandler = CompletableDeferred<Unit>()
        val handlerStopped = AtomicBoolean(false)
        val interrupted = outbox {
            enteredHandler.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                handlerStopped.set(true)
            }
        }
        interrupted.enqueue(event)
        whileRunning(interrupted) { enteredHandler.await() }

        assertTrue(handlerStopped.get())
        clock.advance(2_000)

        whileRunning(outbox { OutboxDelivery.Delivered }) { awaitStatus(event, OutboxStatus.DELIVERED) }
    }

    private fun outbox(
        immediateDeliveryTimeout: kotlin.time.Duration = 5.seconds,
        leaseDuration: kotlin.time.Duration = LEASE.toMillis().milliseconds,
        leaseSafetyMargin: kotlin.time.Duration = 1.seconds,
        onPermanentFailure: (String) -> Unit = {},
        deliver: suspend (OutboxEvent) -> OutboxDelivery,
    ): ReliableEventOutbox {
        val handler = object : OutboxEventHandler {
            override val eventType = EVENT_TYPE

            override suspend fun deliver(event: OutboxEvent) = deliver(event)

            override suspend fun onPermanentFailure(
                event: OutboxEvent,
                error: String,
            ) = onPermanentFailure(error)
        }
        return ReliableEventOutbox(
            store = store,
            handlers = mapOf(EVENT_TYPE to handler),
            logger = Logger.getLogger("ReliableEventOutboxTest").apply { useParentHandlers = false },
            clock = clock,
            immediateDeliveryTimeout = immediateDeliveryTimeout,
            leaseDuration = leaseDuration,
            leaseSafetyMargin = leaseSafetyMargin,
            pollInterval = 1.milliseconds,
        )
    }

    /**
     * The worker uses Dispatchers.IO. Thus, tests of the worker must use real time and not [runTest].
     */
    private suspend fun whileRunning(
        outbox: ReliableEventOutbox,
        block: suspend () -> Unit,
    ) {
        outbox.start()
        try {
            withTimeout(5.seconds) { block() }
        } finally {
            outbox.stop()
        }
    }

    private suspend fun awaitStatus(
        event: OutboxEvent,
        expected: OutboxStatus,
    ) {
        while (status(event) != expected) delay(1.milliseconds)
    }

    private suspend fun status(event: OutboxEvent) = store.findById(event.id)?.status

    private fun event() = OutboxEvent(
        id = UUID.randomUUID(),
        eventType = EVENT_TYPE,
        payload = """{"stable":true}""",
        payloadVersion = 1,
        createdAt = now,
    )

    private class TestClock(
        @Volatile private var current: Instant,
    ) : Clock() {
        fun advance(millis: Long) {
            current = current.plusMillis(millis)
        }

        override fun instant(): Instant = current

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = this
    }

    /**
     * Contains only the lease and status rules that the outbox needs. The SQLite module tests
     * the outbox with the production store.
     */
    private class InMemoryOutboxStore : OutboxStore {
        val failNextScan = AtomicBoolean(false)
        private val records = mutableMapOf<UUID, OutboxEvent>()

        override suspend fun enqueue(event: OutboxEvent) = locked {
            records.putIfAbsent(event.id, event)
            Unit
        }

        override suspend fun findDueEvents(
            limit: Int,
            now: Instant,
        ): List<OutboxEvent> = locked {
            check(!failNextScan.getAndSet(false)) { "database is locked" }
            records.values
                .filter { it.status == OutboxStatus.PENDING && it.nextAttemptAt <= now }
                .sortedBy(OutboxEvent::nextAttemptAt)
                .take(limit)
        }

        override suspend fun claim(
            eventId: UUID,
            now: Instant,
            leaseUntil: Instant,
        ): UUID? = locked {
            val current = records[eventId]
                ?.takeIf { it.status == OutboxStatus.PENDING && it.nextAttemptAt <= now }
                ?: return@locked null
            val leaseToken = UUID.randomUUID()
            records[eventId] = current.copy(
                status = OutboxStatus.IN_FLIGHT,
                leaseUntil = leaseUntil,
                leaseToken = leaseToken,
            )
            leaseToken
        }

        override suspend fun markDelivered(
            eventId: UUID,
            leaseToken: UUID,
            deliveredAt: Instant,
        ) = release(eventId, leaseToken) {
            it.copy(status = OutboxStatus.DELIVERED, deliveredAt = deliveredAt)
        }

        override suspend fun deleteDelivered(
            eventId: UUID,
            leaseToken: UUID,
        ) = locked {
            check(records[eventId]?.leaseToken == leaseToken)
            records.remove(eventId)
            Unit
        }

        override suspend fun scheduleRetry(
            eventId: UUID,
            leaseToken: UUID,
            attempts: Int,
            nextAttemptAt: Instant,
            error: String,
        ) = release(eventId, leaseToken) {
            it.copy(
                status = OutboxStatus.PENDING,
                attempts = attempts,
                nextAttemptAt = nextAttemptAt,
                lastError = error,
            )
        }

        override suspend fun markFailed(
            eventId: UUID,
            leaseToken: UUID,
            error: String,
        ) = release(eventId, leaseToken) {
            it.copy(status = OutboxStatus.FAILED, attempts = it.attempts + 1, lastError = error)
        }

        override suspend fun recoverExpiredLeases(now: Instant) = locked {
            records.replaceAll { _, event ->
                if (event.status == OutboxStatus.IN_FLIGHT && event.leaseUntil!! <= now) {
                    event.copy(
                        status = OutboxStatus.PENDING,
                        leaseUntil = null,
                        leaseToken = null,
                        nextAttemptAt = now,
                    )
                } else {
                    event
                }
            }
        }

        override suspend fun replayFailed(
            eventId: UUID,
            now: Instant,
        ): Boolean = locked {
            val failed = records[eventId]?.takeIf { it.status == OutboxStatus.FAILED } ?: return@locked false
            records[eventId] = failed.copy(status = OutboxStatus.PENDING, nextAttemptAt = now)
            true
        }

        override suspend fun listFailed(limit: Int): List<OutboxEvent> = locked {
            records.values.filter { it.status == OutboxStatus.FAILED }.take(limit)
        }

        override suspend fun deleteFailed(eventId: UUID): Boolean = locked {
            records.values.removeIf { it.id == eventId && it.status == OutboxStatus.FAILED }
        }

        override suspend fun findById(eventId: UUID): OutboxEvent? = locked { records[eventId] }

        override suspend fun getMetrics() = OutboxMetrics(
            pendingCount = 0,
            oldestPendingAt = null,
            retryCount = 0,
            permanentlyFailedCount = 0,
            lastSuccessfulDeliveryAt = null,
        )

        private fun release(
            eventId: UUID,
            leaseToken: UUID,
            transition: (OutboxEvent) -> OutboxEvent,
        ) = locked {
            val current = records.getValue(eventId)
            check(current.leaseToken == leaseToken) { "The lease is not current" }
            records[eventId] = transition(current).copy(leaseUntil = null, leaseToken = null)
        }

        private fun <T> locked(block: () -> T): T = synchronized(records, block)
    }

    private companion object {
        const val EVENT_TYPE = "test.event"
        const val MAX_BACKOFF_SECONDS = 15L * 60
        val LEASE: Duration = Duration.ofSeconds(30)
    }
}
