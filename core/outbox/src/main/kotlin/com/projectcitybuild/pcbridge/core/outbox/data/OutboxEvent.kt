package com.projectcitybuild.pcbridge.core.outbox.data

import java.time.Instant
import java.util.UUID

data class OutboxEvent(
    val id: UUID,
    val eventType: String,
    val payload: String,
    val payloadVersion: Int,
    val createdAt: Instant,
    val attempts: Int = 0,
    val nextAttemptAt: Instant = createdAt,
    val status: OutboxStatus = OutboxStatus.PENDING,
    val leaseUntil: Instant? = null,
    val leaseToken: UUID? = null,
    val lastError: String? = null,
    val deliveredAt: Instant? = null,
    val coalescingKey: String? = null,
)
