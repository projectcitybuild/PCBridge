package com.projectcitybuild.pcbridge.core.outbox.contracts

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent

interface OutboxEventHandler {
    val eventType: String
    val eventTypes: Set<String>
        get() = setOf(eventType)

    suspend fun deliver(event: OutboxEvent): OutboxDelivery

    suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) = Unit
}
