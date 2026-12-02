package com.projectcitybuild.pcbridge.features.votes.domain.services

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.projectcitybuild.pcbridge.core.outbox.data.ImmediateDeliveryResult
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.votes.domain.data.PendingVoteRecord
import com.projectcitybuild.pcbridge.features.votes.domain.data.PendingVoteStatus
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration.Companion.milliseconds

class VoteProcessor internal constructor(
    private val outbox: ReliableEventOutbox,
    private val logger: Logger,
    private val pendingVotes: PendingVoteStore,
) {
    private val processingMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var migrationWorker: Job? = null

    fun start() {
        if (migrationWorker?.isActive == true) return
        migrationWorker = scope.launch {
            while (isActive && pendingVotes.all().isNotEmpty()) {
                try {
                    importLegacyVotes()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (failure: Exception) {
                    logger.log(Level.SEVERE, "Could not migrate pending Votifier votes to the shared outbox", failure)
                    delay(LEGACY_MIGRATION_RETRY_MILLIS.milliseconds)
                }
            }
        }
    }

    suspend fun stop() {
        val current = migrationWorker
        migrationWorker = null
        current?.cancelAndJoin()
        logger.info("Votifier stopped; legacy pending votes remaining: ${pendingVotes.all().size}")
    }

    suspend fun process(vote: Vote) {
        val eventId = UUID.fromString(pendingVotes.eventIdFor(vote))
        processingMutex.withLock {
            val existing = outbox.findById(eventId)
            val event = if (existing != null) {
                existing
            } else {
                val legacy = pendingVotes.get(eventId.toString())
                val pending = legacy?.toOutboxEvent() ?: voteEvent(eventId, vote)
                outbox.enqueue(pending)
                pendingVotes.remove(eventId.toString())
                pending
            }

            when (outbox.submitImmediately(event)) {
                ImmediateDeliveryResult.DELIVERED -> Unit
                ImmediateDeliveryResult.PENDING,
                ImmediateDeliveryResult.FAILED,
                -> throw VoteNotAcceptedException()
            }
        }
    }

    private suspend fun importLegacyVotes() {
        processingMutex.withLock {
            pendingVotes.all().forEach { record ->
                val eventId = UUID.fromString(record.eventId)
                if (outbox.findById(eventId) == null) {
                    outbox.enqueue(record.toOutboxEvent())
                }
                pendingVotes.remove(record.eventId)
                logger.info("Migrated legacy Votifier vote $eventId to the shared outbox")
            }
        }
    }

    private fun PendingVoteRecord.toOutboxEvent(): OutboxEvent {
        val createdAt = Instant.ofEpochMilli(vote.timestamp)
        return voteEvent(UUID.fromString(eventId), vote).copy(
            attempts = attempts,
            nextAttemptAt = Instant.ofEpochMilli(nextAttemptAtMillis),
            status = when (status) {
                PendingVoteStatus.PENDING -> OutboxStatus.PENDING
                PendingVoteStatus.FAILED -> OutboxStatus.FAILED
            },
            lastError = failure,
            createdAt = createdAt,
        )
    }

    private fun voteEvent(
        eventId: UUID,
        vote: Vote,
    ): OutboxEvent {
        val createdAt = Instant.ofEpochMilli(vote.timestamp)
        val payload = JsonObject().apply {
            addProperty("event_id", eventId.toString())
            addProperty("event_type", VOTE_EVENT_TYPE)
            add(
                "payload",
                JsonObject().apply {
                    addProperty("username", vote.username)
                    addProperty("service_name", vote.serviceName)
                    addProperty("address", vote.address)
                    addProperty("timestamp", vote.timestamp)
                    add("additional_data", vote.additionalData?.let(::JsonPrimitive) ?: JsonNull.INSTANCE)
                },
            )
        }
        return OutboxEvent(
            id = eventId,
            eventType = VOTE_EVENT_TYPE,
            payload = payload.toString(),
            payloadVersion = PAYLOAD_VERSION,
            createdAt = createdAt,
            nextAttemptAt = createdAt,
        )
    }

    private companion object {
        const val VOTE_EVENT_TYPE = "minecraft.vote"
        const val PAYLOAD_VERSION = 1
        const val LEGACY_MIGRATION_RETRY_MILLIS = 1_000L
    }
}

internal class VoteNotAcceptedException : Exception()
