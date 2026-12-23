package com.projectcitybuild.pcbridge.core.outbox.contracts

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxMetrics
import java.time.Instant
import java.util.UUID

interface OutboxStore {
    suspend fun enqueue(event: OutboxEvent)

    suspend fun findDueEvents(
        limit: Int,
        now: Instant,
    ): List<OutboxEvent>

    suspend fun claim(
        eventId: UUID,
        now: Instant,
        leaseUntil: Instant,
    ): UUID?

    suspend fun markDelivered(
        eventId: UUID,
        leaseToken: UUID,
        deliveredAt: Instant,
    )

    suspend fun deleteDelivered(
        eventId: UUID,
        leaseToken: UUID,
    )

    suspend fun scheduleRetry(
        eventId: UUID,
        leaseToken: UUID,
        attempts: Int,
        nextAttemptAt: Instant,
        error: String,
    )

    suspend fun markFailed(
        eventId: UUID,
        leaseToken: UUID,
        error: String,
    )

    suspend fun recoverExpiredLeases(now: Instant)

    suspend fun replayFailed(
        eventId: UUID,
        now: Instant,
    ): Boolean

    suspend fun listFailed(limit: Int): List<OutboxEvent>

    suspend fun deleteFailed(eventId: UUID): Boolean

    suspend fun findById(eventId: UUID): OutboxEvent?

    suspend fun getMetrics(): OutboxMetrics
}
