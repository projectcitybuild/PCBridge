package com.projectcitybuild.pcbridge.core.outbox.data

import java.time.Instant

data class OutboxMetrics(
    val pendingCount: Long,
    val oldestPendingAt: Instant?,
    val retryCount: Long,
    val permanentlyFailedCount: Long,
    val lastSuccessfulDeliveryAt: Instant?,
)
