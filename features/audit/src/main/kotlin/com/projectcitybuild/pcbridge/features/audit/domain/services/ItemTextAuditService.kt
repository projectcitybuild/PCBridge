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
                nextAttemptAt = occurredAt.plusSeconds(debounceSeconds(contentType)),
                coalescingKey = coalescingKey(playerUUID, contentType, metadata),
            ),
        )
    }

    private fun debounceSeconds(contentType: String): Long = when (contentType) {
        "sign" -> SIGN_DEBOUNCE_SECONDS
        "book" -> BOOK_DEBOUNCE_SECONDS
        else -> 0
    }

    private fun coalescingKey(
        playerUUID: UUID,
        contentType: String,
        metadata: JsonObject,
    ): String? {
        if (contentType == "book") {
            return "item.text.audit:book:$playerUUID"
        }
        if (contentType == "sign") {
            val world = metadata.stringValue("world_uuid") ?: return null
            val x = metadata.stringValue("x") ?: return null
            val y = metadata.stringValue("y") ?: return null
            val z = metadata.stringValue("z") ?: return null

            return "item.text.audit:sign:$world:$x:$y:$z"
        }
        return null
    }

    private fun JsonObject.stringValue(name: String): String? = get(name)
        ?.takeIf { it.isJsonPrimitive }
        ?.asString

    private companion object {
        const val EVENT_TYPE = "item.text.audit"
        const val PAYLOAD_VERSION = 1
        const val SIGN_DEBOUNCE_SECONDS = 30L
        const val BOOK_DEBOUNCE_SECONDS = 5L

        val CONTENT_TYPES = setOf("sign", "book", "item_rename")
    }
}
