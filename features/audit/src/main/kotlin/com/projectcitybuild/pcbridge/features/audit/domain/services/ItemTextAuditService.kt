package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ItemContentAuditMetadata
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest.ContentType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequestPlayer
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
        contentType: ContentType,
        content: String,
        textFields: Map<String, String>,
        metadata: ItemContentAuditMetadata,
    ) {
        val occurredAt = clock.instant()
        val eventId = eventIdGenerator()
        val event = StoreItemContentAuditRequest(
            eventId = eventId,
            occurredAt = occurredAt.toString(),
            player = StoreItemContentAuditRequestPlayer(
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
                nextAttemptAt = occurredAt.plusSeconds(debounceSeconds(contentType)),
                coalescingKey = coalescingKey(playerUUID, contentType, metadata),
            ),
        )
    }

    private fun debounceSeconds(contentType: ContentType): Long = when (contentType) {
        ContentType.sign -> SIGN_DEBOUNCE_SECONDS
        ContentType.book -> BOOK_DEBOUNCE_SECONDS
        else -> 0
    }

    private fun coalescingKey(
        playerUUID: UUID,
        contentType: ContentType,
        metadata: ItemContentAuditMetadata,
    ): String? {
        if (contentType == ContentType.book) {
            return "item.text.audit:book:$playerUUID"
        }
        if (contentType == ContentType.sign) {
            val world = metadata.worldUuid ?: return null
            val x = metadata.x ?: return null
            val y = metadata.y ?: return null
            val z = metadata.z ?: return null

            return "item.text.audit:sign:$world:$x:$y:$z"
        }
        return null
    }

    private companion object {
        const val EVENT_TYPE = "item.text.audit"
        const val PAYLOAD_VERSION = 1
        const val SIGN_DEBOUNCE_SECONDS = 30L
        const val BOOK_DEBOUNCE_SECONDS = 5L
    }
}
