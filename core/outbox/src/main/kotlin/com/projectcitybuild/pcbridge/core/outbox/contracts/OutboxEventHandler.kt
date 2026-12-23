package com.projectcitybuild.pcbridge.core.outbox.contracts

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent

interface OutboxEventHandler {
    val eventType: String

    val supportedPayloadVersions: Set<Int>
        get() = setOf(1)

    val eventTypes: Set<String>
        get() = setOf(eventType)

    /**
     * Deletes each event after its delivery. Use this for events that are
     * frequent or that contain data which must not stay on the server.
     *
     * The outbox does not know the ID of a deleted event, thus it cannot
     * ignore the same event if something adds it again.
     */
    val deleteAfterDelivery: Boolean
        get() = false

    suspend fun deliver(event: OutboxEvent): OutboxDelivery

    suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) = Unit
}
