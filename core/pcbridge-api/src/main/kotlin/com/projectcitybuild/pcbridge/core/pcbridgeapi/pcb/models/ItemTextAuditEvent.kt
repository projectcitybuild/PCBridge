package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

data class ItemTextAuditPlayer(
    val uuid: String,
    val name: String,
)

data class ItemTextAuditEvent(
    @SerializedName("event_id")
    val eventId: String,
    @SerializedName("occurred_at")
    val occurredAt: String,
    val player: ItemTextAuditPlayer,
    @SerializedName("content_type")
    val contentType: String,
    val content: String,
    @SerializedName("text_fields")
    val textFields: Map<String, String>,
    val metadata: JsonObject,
)
