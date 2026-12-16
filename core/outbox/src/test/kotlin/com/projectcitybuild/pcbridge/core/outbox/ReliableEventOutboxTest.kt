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
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.logging.Logger
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ReliableEventOutboxTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun `immediate delivery persists first and marks the event delivered`() = runTest {
        val store = InMemoryOutboxStore()
        val event = event()
        val handler = handler { deliveredEvent ->
            assertEquals(OutboxStatus.IN_FLIGHT, store.findById(deliveredEvent.id)?.status)
            OutboxDelivery.Delivered
        }
        val outbox = outbox(store, handler)

        assertEquals(ImmediateDeliveryResult.DELIVERED, outbox.submitImmediately(event))
        assertEquals(OutboxStatus.DELIVERED, store.findById(event.id)?.status)
    }

    @Test
    fun `transient failure schedules retry after the requested delay`() = runTest {
        val store = InMemoryOutboxStore()
        val event = event()
        val handler = handler {
            OutboxDelivery.Retryable("temporary outage", retryAfter = 30.seconds)
        }
        val outbox = outbox(store, handler)

        assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))
        val retried = store.findById(event.id)!!
        assertEquals(OutboxStatus.PENDING, retried.status)
        assertEquals(1, retried.attempts)
        assertEquals(now.plusSeconds(30), retried.nextAttemptAt)
        assertEquals("temporary outage", retried.lastError)
    }

    @Test
    fun `permanent failure remains inspectable and can be replayed`() = runTest {
        val store = InMemoryOutboxStore()
        val event = event()
        var permanentFailure: String? = null
        val handler = object : OutboxEventHandler {
            override val eventType = event.eventType

            override suspend fun deliver(event: OutboxEvent) = OutboxDelivery.PermanentFailure("invalid payload")

            override suspend fun onPermanentFailure(
                event: OutboxEvent,
                error: String,
            ) {
                permanentFailure = error
            }
        }
        val outbox = outbox(store, handler)

        assertEquals(ImmediateDeliveryResult.FAILED, outbox.submitImmediately(event))
        assertEquals("invalid payload", permanentFailure)
        assertEquals(OutboxStatus.FAILED, store.findById(event.id)?.status)
        assertTrue(outbox.replayFailed(event.id))
        assertEquals(OutboxStatus.PENDING, store.findById(event.id)?.status)
        assertFalse(outbox.replayFailed(event.id))
    }

    @Test
    fun `unsupported payload version is permanently failed without invoking handler`() = runTest {
        val store = InMemoryOutboxStore()
        val event = event().copy(payloadVersion = 2)
        val deliveries = AtomicInteger()
        val outbox = outbox(
            store,
            handler {
                deliveries.incrementAndGet()
                OutboxDelivery.Delivered
            },
        )

        assertEquals(ImmediateDeliveryResult.FAILED, outbox.submitImmediately(event))
        assertEquals(0, deliveries.get())
        assertEquals(OutboxStatus.FAILED, store.findById(event.id)?.status)
        assertTrue(store.findById(event.id)?.lastError?.contains("Unsupported payload version 2") == true)
    }

    @Test
    fun `simultaneous immediate submissions do not deliver an event twice`() = runTest {
        val store = InMemoryOutboxStore()
        val event = event()
        val enteredHandler = CompletableDeferred<Unit>()
        val allowDelivery = CompletableDeferred<Unit>()
        val deliveries = AtomicInteger()
        val handler = handler {
            deliveries.incrementAndGet()
            enteredHandler.complete(Unit)
            allowDelivery.await()
            OutboxDelivery.Delivered
        }
        val outbox = outbox(store, handler)
        val firstSubmission = async { outbox.submitImmediately(event) }
        withTimeout(1_000.milliseconds) { enteredHandler.await() }

        assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))
        allowDelivery.complete(Unit)

        assertEquals(ImmediateDeliveryResult.DELIVERED, firstSubmission.await())
        assertEquals(1, deliveries.get())
    }

    private fun outbox(
        store: InMemoryOutboxStore,
        handler: OutboxEventHandler,
    ) = ReliableEventOutbox(
        store = store,
        handlers = handler.eventTypes.associateWith { handler },
        logger = Logger.getLogger("ReliableEventOutboxTest"),
        clock = Clock.fixed(now, ZoneOffset.UTC),
        random = Random(1),
    )

    private fun handler(delivery: suspend (OutboxEvent) -> OutboxDelivery) = object : OutboxEventHandler {
        override val eventType = "test.event"

        override suspend fun deliver(event: OutboxEvent): OutboxDelivery = delivery(event)
    }

    private fun event(): OutboxEvent {
        val createdAt = now
        return OutboxEvent(
            id = UUID.randomUUID(),
            eventType = "test.event",
            payload = """{"stable":true}""",
            payloadVersion = 1,
            createdAt = createdAt,
        )
    }

    private class InMemoryOutboxStore : OutboxStore {
        private val records = mutableMapOf<UUID, OutboxEvent>()

        override suspend fun enqueue(event: OutboxEvent) {
            val existing = records[event.id]
            require(
                existing == null || existing.eventType == event.eventType && existing.payload == event.payload &&
                    existing.payloadVersion == event.payloadVersion,
            ) {
                "Outbox event ID was reused with different content"
            }
            if (existing == null) records[event.id] = event
        }

        override suspend fun findDueEvents(
            limit: Int,
            now: Instant,
        ): List<OutboxEvent> = records.values
            .filter { it.status == OutboxStatus.PENDING && !it.nextAttemptAt.isAfter(now) }
            .sortedBy(OutboxEvent::nextAttemptAt)
            .take(limit)

        override suspend fun claim(
            eventId: UUID,
            now: Instant,
            leaseUntil: Instant,
        ): UUID? {
            val current = records[eventId] ?: return null
            if (current.status != OutboxStatus.PENDING || current.nextAttemptAt.isAfter(now)) return null
            val leaseToken = UUID.randomUUID()
            records[eventId] = current.copy(
                status = OutboxStatus.IN_FLIGHT,
                leaseUntil = leaseUntil,
                leaseToken = leaseToken,
            )
            return leaseToken
        }

        override suspend fun markDelivered(
            eventId: UUID,
            leaseToken: UUID,
            deliveredAt: Instant,
        ) {
            val current = records.getValue(eventId)
            check(current.leaseToken == leaseToken)
            records[eventId] = current.copy(
                status = OutboxStatus.DELIVERED,
                deliveredAt = deliveredAt,
                leaseUntil = null,
                leaseToken = null,
                lastError = null,
            )
        }

        override suspend fun scheduleRetry(
            eventId: UUID,
            leaseToken: UUID,
            attempts: Int,
            nextAttemptAt: Instant,
            error: String,
        ) {
            val current = records.getValue(eventId)
            check(current.leaseToken == leaseToken)
            records[eventId] = current.copy(
                status = OutboxStatus.PENDING,
                attempts = attempts,
                nextAttemptAt = nextAttemptAt,
                leaseUntil = null,
                leaseToken = null,
                lastError = error,
            )
        }

        override suspend fun markFailed(
            eventId: UUID,
            leaseToken: UUID,
            error: String,
        ) {
            val current = records.getValue(eventId)
            check(current.leaseToken == leaseToken)
            records[eventId] = current.copy(
                status = OutboxStatus.FAILED,
                attempts = current.attempts + 1,
                leaseUntil = null,
                leaseToken = null,
                lastError = error,
            )
        }

        override suspend fun recoverExpiredLeases(now: Instant) {
            records.replaceAll { _, current ->
                if (current.status == OutboxStatus.IN_FLIGHT &&
                    current.leaseUntil?.isAfter(now) == false
                ) {
                    current.copy(
                        status = OutboxStatus.PENDING,
                        leaseUntil = null,
                        leaseToken = null,
                        nextAttemptAt = now,
                    )
                } else {
                    current
                }
            }
        }

        override suspend fun replayFailed(
            eventId: UUID,
            now: Instant,
        ): Boolean {
            val current = records[eventId] ?: return false
            if (current.status != OutboxStatus.FAILED) return false
            records[eventId] = current.copy(
                status = OutboxStatus.PENDING,
                nextAttemptAt = now,
                leaseUntil = null,
                leaseToken = null,
                lastError = null,
            )
            return true
        }

        override suspend fun listFailed(limit: Int): List<OutboxEvent> = records.values
            .filter { it.status == OutboxStatus.FAILED }
            .sortedWith(compareBy(OutboxEvent::createdAt, { it.id.toString() }))
            .take(limit)

        override suspend fun deleteFailed(eventId: UUID): Boolean {
            val current = records[eventId] ?: return false
            if (current.status != OutboxStatus.FAILED) return false
            records.remove(eventId)
            return true
        }

        override suspend fun findById(eventId: UUID): OutboxEvent? = records[eventId]

        override suspend fun getMetrics(): OutboxMetrics {
            val pending = records.values.filter {
                it.status == OutboxStatus.PENDING || it.status == OutboxStatus.IN_FLIGHT
            }
            return OutboxMetrics(
                pendingCount = pending.size.toLong(),
                oldestPendingAt = pending.minOfOrNull(OutboxEvent::createdAt),
                retryCount = pending.sumOf { it.attempts.toLong() },
                permanentlyFailedCount = records.values.count { it.status == OutboxStatus.FAILED }.toLong(),
                lastSuccessfulDeliveryAt = records.values.mapNotNull(OutboxEvent::deliveredAt).maxOrNull(),
            )
        }
    }
}
