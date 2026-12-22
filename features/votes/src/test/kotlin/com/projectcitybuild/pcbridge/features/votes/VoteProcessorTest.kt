package com.projectcitybuild.pcbridge.features.votes

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.data.ImmediateDeliveryResult
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import com.projectcitybuild.pcbridge.features.votes.domain.services.PendingVoteStore
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteNotAcceptedException
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.nio.file.Path
import java.time.Instant
import java.util.UUID
import java.util.logging.Logger

class VoteProcessorTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `vote event is durably enqueued before immediate delivery`() = runTest {
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.findById(any())).thenReturn(null)
        whenever(outbox.submitImmediately(any())).thenReturn(ImmediateDeliveryResult.DELIVERED)
        val pendingVotes = PendingVoteStore(temporaryDirectory.resolve("queue.json"))
        val processor = processor(outbox, pendingVotes)

        processor.process(testVote())

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        verify(outbox).submitImmediately(event.capture())
        assertEquals(2, event.allValues.size)
        assertEquals(event.firstValue.id, event.secondValue.id)
        assertEquals(pendingVotes.eventIdFor(testVote()), event.firstValue.id.toString())
        assertEquals("minecraft.vote", event.firstValue.eventType)
        assertEquals(OutboxStatus.PENDING, event.firstValue.status)
        val envelope = JsonParser.parseString(event.firstValue.payload).asJsonObject
        assertEquals(event.firstValue.id.toString(), envelope.get("event_id").asString)
        assertEquals("minecraft.vote", envelope.get("event_type").asString)
        assertEquals("ExamplePlayer", envelope.getAsJsonObject("payload").get("username").asString)
        assertFalse(envelope.getAsJsonObject("payload").has("player_uuid"))
    }

    @Test
    fun `pending or failed immediate delivery is never acknowledged as success`() = runTest {
        listOf(ImmediateDeliveryResult.PENDING, ImmediateDeliveryResult.FAILED).forEach { result ->
            val outbox = mock<ReliableEventOutbox>()
            whenever(outbox.findById(any())).thenReturn(null)
            whenever(outbox.submitImmediately(any())).thenReturn(result)
            val processor = processor(
                outbox,
                PendingVoteStore(temporaryDirectory.resolve("$result/queue.json")),
            )

            try {
                processor.process(testVote())
                error("Expected the vote to remain unaccepted")
            } catch (_: VoteNotAcceptedException) {
                // The persistent outbox owns the event, but the Votifier sender must not receive success.
            }

            verify(outbox).enqueue(any())
        }
    }

    @Test
    fun `legacy pending vote is moved to the shared outbox with its event identity`() = runBlocking<Unit> {
        val file = temporaryDirectory.resolve("legacy/queue.json")
        val legacyStore = PendingVoteStore(file)
        val vote = testVote()
        val legacyRecord = legacyStore.enqueue(vote)
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.findById(any())).thenReturn(null)
        val processor = processor(outbox, legacyStore)

        processor.migrate(legacyStore)

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        assertEquals(legacyRecord.eventId, event.firstValue.id.toString())
        assertEquals(OutboxStatus.PENDING, event.firstValue.status)
        assertTrue(legacyStore.all().isEmpty())
    }

    @Test
    fun `legacy failed vote remains failed after migration`() = runBlocking<Unit> {
        val legacyStore = PendingVoteStore(temporaryDirectory.resolve("failed/queue.json"))
        val record = legacyStore.enqueue(testVote())
        legacyStore.markFailed(record.eventId, "HTTP 422")
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.findById(any())).thenReturn(null)
        val processor = processor(outbox, legacyStore)

        processor.migrate(legacyStore)

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        assertEquals(OutboxStatus.FAILED, event.firstValue.status)
        assertEquals("HTTP 422", event.firstValue.lastError)
    }

    @Test
    fun `already migrated legacy event is not enqueued again`() = runBlocking<Unit> {
        val legacyStore = PendingVoteStore(temporaryDirectory.resolve("already-migrated/queue.json"))
        val record = legacyStore.enqueue(testVote())
        val existing = OutboxEvent(
            id = UUID.fromString(record.eventId),
            eventType = "minecraft.vote",
            payload = "stored",
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
        )
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.findById(existing.id)).thenReturn(existing)
        val processor = processor(outbox, legacyStore)

        processor.migrate(legacyStore)

        verify(outbox, never()).enqueue(any())
        assertTrue(legacyStore.all().isEmpty())
    }

    @Test
    fun `legacy vote is kept when the outbox cannot store it`() = runBlocking<Unit> {
        val file = temporaryDirectory.resolve("outbox-failure/queue.json")
        val legacyStore = PendingVoteStore(file)
        val record = legacyStore.enqueue(testVote())
        val attempted = CompletableDeferred<Unit>()
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.findById(any())).thenReturn(null)
        whenever(outbox.enqueue(any())).thenAnswer {
            attempted.complete(Unit)
            throw IllegalStateException("database is locked")
        }
        val processor = processor(outbox, legacyStore)

        processor.start()
        withTimeout(5_000) { attempted.await() }
        processor.stop()

        assertEquals(listOf(record.eventId), PendingVoteStore(file).all().map { it.eventId })
    }

    @Test
    fun `resent vote has the same event ID after a restart`() {
        val file = temporaryDirectory.resolve("restart/queue.json")

        val beforeRestart = PendingVoteStore(file).eventIdFor(testVote())
        val afterRestart = PendingVoteStore(file)

        assertEquals(beforeRestart, afterRestart.eventIdFor(testVote()))
        assertNotEquals(beforeRestart, afterRestart.eventIdFor(testVote().copy(timestamp = 1735689600124)))
    }

    /**
     * The migration uses Dispatchers.IO. Thus, this function must use real time and not runTest.
     */
    private suspend fun VoteProcessor.migrate(legacyStore: PendingVoteStore) {
        start()
        try {
            withTimeout(5_000) {
                while (legacyStore.all().isNotEmpty()) delay(1)
            }
        } finally {
            stop()
        }
    }

    private fun processor(
        outbox: ReliableEventOutbox,
        pendingVotes: PendingVoteStore,
    ) = VoteProcessor(
        outbox = outbox,
        logger = Logger.getLogger("VoteProcessorTest").apply { useParentHandlers = false },
        pendingVotes = pendingVotes,
    )

    private fun testVote() = Vote(
        serviceName = "ExampleVoteSite",
        username = "ExamplePlayer",
        address = "203.0.113.10",
        timestamp = 1735689600123,
    )
}
