package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.ImmediateDeliveryResult
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.logging.Logger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Tests the outbox with the production store. Each [session] opens the database again, as a
 * server restart does.
 */
class SqliteOutboxDeliveryTest {
    @TempDir
    lateinit var tempDir: Path

    private val start = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun `delivery interrupted by a restart is completed once by the next session`() = runBlocking {
        val event = event()
        val deliveryStarted = CompletableDeferred<Unit>()
        session(
            at = start,
            deliver = {
                deliveryStarted.complete(Unit)
                awaitCancellation()
            },
        ) { outbox ->
            outbox.enqueue(event)
            deliveryStarted.await()
        }

        val delivered = ConcurrentLinkedQueue<UUID>()
        repeat(2) { restart ->
            session(
                at = start.plusSeconds(60L * (restart + 1)),
                deliver = {
                    delivered += it.id
                    OutboxDelivery.Delivered
                },
            ) { outbox -> outbox.awaitStatus(event, OutboxStatus.DELIVERED) }
        }

        assertEquals(listOf(event.id), delivered.toList())
    }

    @Test
    fun `retry state is kept across a restart`() = runBlocking {
        val event = event()
        session(at = start, deliver = { OutboxDelivery.Retryable("offline") }) { outbox ->
            assertEquals(ImmediateDeliveryResult.PENDING, outbox.submitImmediately(event))
            // The worker can claim the event first. Then the submission returns
            // before the worker records the attempt.
            outbox.awaitAttempts(event, 1)
        }

        session(at = start.plusSeconds(60), deliver = { OutboxDelivery.PermanentFailure("rejected") }) { outbox ->
            outbox.awaitStatus(event, OutboxStatus.FAILED)
            assertEquals(2, outbox.listFailed(10).single().attempts)
        }
    }

    @Test
    fun `worker and immediate submissions deliver each event once`() = runBlocking {
        val delivered = ConcurrentLinkedQueue<UUID>()
        val events = List(50) { event() }

        session(
            at = start,
            deliver = {
                delivered += it.id
                OutboxDelivery.Delivered
            },
        ) { outbox ->
            events.forEach { outbox.submitImmediately(it) }
            events.forEach { outbox.awaitStatus(it, OutboxStatus.DELIVERED) }
        }

        assertEquals(events.map { it.id }.sorted(), delivered.sorted())
    }

    @Test
    fun `an event that must not stay is deleted after its delivery, but not after a failure`() = runBlocking {
        val delivered = event()
        val rejected = event()

        session(
            at = start,
            deleteAfterDelivery = true,
            deliver = {
                if (it.id == rejected.id) OutboxDelivery.PermanentFailure("rejected") else OutboxDelivery.Delivered
            },
        ) { outbox ->
            outbox.enqueue(delivered)
            outbox.enqueue(rejected)
            while (outbox.findById(delivered.id) != null) delay(1.milliseconds)
            outbox.awaitStatus(rejected, OutboxStatus.FAILED)
        }
    }

    private suspend fun session(
        at: Instant,
        deleteAfterDelivery: Boolean = false,
        deliver: suspend (OutboxEvent) -> OutboxDelivery,
        block: suspend (ReliableEventOutbox) -> Unit,
    ) {
        val handler = object : OutboxEventHandler {
            override val eventType = EVENT_TYPE
            override val deleteAfterDelivery = deleteAfterDelivery

            override suspend fun deliver(event: OutboxEvent) = deliver(event)
        }
        SqlitePersistenceStore(tempDir.resolve("outbox.db")).use { database ->
            val outbox = ReliableEventOutbox(
                store = SqliteStores(database).apply { open() },
                handlers = mapOf(EVENT_TYPE to handler),
                logger = Logger.getLogger("SqliteOutboxDeliveryTest").apply { useParentHandlers = false },
                clock = Clock.fixed(at, ZoneOffset.UTC),
                pollInterval = 1.milliseconds,
            )
            outbox.start()
            try {
                withTimeout(10.seconds) { block(outbox) }
            } finally {
                outbox.stop()
            }
        }
    }

    private suspend fun ReliableEventOutbox.awaitStatus(
        event: OutboxEvent,
        expected: OutboxStatus,
    ) {
        while (findById(event.id)?.status != expected) delay(1.milliseconds)
    }

    private suspend fun ReliableEventOutbox.awaitAttempts(
        event: OutboxEvent,
        expected: Int,
    ) {
        while (findById(event.id)?.attempts != expected) delay(1.milliseconds)
    }

    private fun event() = OutboxEvent(
        id = UUID.randomUUID(),
        eventType = EVENT_TYPE,
        payload = "{}",
        payloadVersion = 1,
        createdAt = start,
    )

    private companion object {
        const val EVENT_TYPE = "test.event"
    }
}
