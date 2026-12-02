package com.projectcitybuild.pcbridge.core.outbox.contracts

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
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
    ): Boolean

    suspend fun markDelivered(
        eventId: UUID,
        deliveredAt: Instant,
    )

    suspend fun scheduleRetry(
        eventId: UUID,
        attempts: Int,
        nextAttemptAt: Instant,
        error: String,
    )

    suspend fun markFailed(
        eventId: UUID,
        error: String,
    )

    suspend fun recoverExpiredLeases(now: Instant)

    suspend fun replayFailed(
        eventId: UUID,
        now: Instant,
    ): Boolean

    suspend fun findById(eventId: UUID): OutboxEvent?
}
