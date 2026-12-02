package com.projectcitybuild.pcbridge.core.outbox.contracts

import kotlin.time.Duration

sealed interface OutboxDelivery {
    data object Delivered : OutboxDelivery

    data class Retryable(
        val error: String,
        val retryAfter: Duration? = null,
    ) : OutboxDelivery

    data class PermanentFailure(
        val error: String,
    ) : OutboxDelivery
}
