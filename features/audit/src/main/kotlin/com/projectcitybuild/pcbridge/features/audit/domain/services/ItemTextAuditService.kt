package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.ItemTextAuditEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.ItemTextAuditPlayer
import java.time.Clock
import java.util.UUID

class ItemTextAuditService(
    private val outbox: ReliableEventOutbox,
    private val clock: Clock = Clock.systemUTC(),
    private val eventIdGenerator: () -> UUID = UUID::randomUUID,
) {
    suspend fun record(
        playerUUID: UUID,
        playerName: String,
        contentType: String,
        content: String,
        textFields: Map<String, String>,
        metadata: JsonObject,
    ) {
        require(contentType in CONTENT_TYPES)

        val occurredAt = clock.instant()
        val eventId = eventIdGenerator()
        val event = ItemTextAuditEvent(
            eventId = eventId.toString(),
            occurredAt = occurredAt.toString(),
            player = ItemTextAuditPlayer(
                uuid = playerUUID.toString(),
                name = playerName,
            ),
            contentType = contentType,
            content = content,
            textFields = textFields,
            metadata = metadata,
        )
        outbox.enqueue(
            OutboxEvent(
                id = eventId,
                eventType = EVENT_TYPE,
                payload = Gson().toJson(event),
                payloadVersion = PAYLOAD_VERSION,
                createdAt = occurredAt,
                nextAttemptAt = occurredAt,
            ),
        )
    }

    private companion object {
        const val EVENT_TYPE = "item.text.audit"
        const val PAYLOAD_VERSION = 1

        val CONTENT_TYPES = setOf("sign", "book", "item_rename")
    }
}
