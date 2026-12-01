package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.google.gson.JsonParser
import com.google.gson.TypeAdapter
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter

@JsonAdapter(CommandExecutionEventAdapter::class)
data class CommandExecutionEvent(
    val id: String,
    @SerializedName("player_uuid")
    val playerUUID: String?,
    @SerializedName("elevation_id")
    val elevationId: Long?,
    @SerializedName("actor_type")
    val actorType: String,
    @SerializedName("command_root")
    val commandRoot: String,
    @SerializedName("command_input")
    val commandInput: String?,
    @SerializedName("was_op")
    val wasOp: Boolean,
    val outcome: String,
    @SerializedName("created_at")
    val createdAt: String,
)

class CommandExecutionEventAdapter : TypeAdapter<CommandExecutionEvent>() {
    override fun write(
        writer: JsonWriter,
        event: CommandExecutionEvent?,
    ) {
        if (event == null) {
            writer.nullValue()
            return
        }

        val serializeNulls = writer.serializeNulls
        writer.serializeNulls = true
        try {
            writer.beginObject()
            writer.name("id").value(event.id)
            writer.name("player_uuid")
            nullableString(writer, event.playerUUID)
            writer.name("elevation_id")
            if (event.elevationId == null) writer.nullValue() else writer.value(event.elevationId)
            writer.name("actor_type").value(event.actorType)
            writer.name("command_root").value(event.commandRoot)
            writer.name("command_input")
            nullableString(writer, event.commandInput)
            writer.name("was_op").value(event.wasOp)
            writer.name("outcome").value(event.outcome)
            writer.name("created_at").value(event.createdAt)
            writer.endObject()
        } finally {
            writer.serializeNulls = serializeNulls
        }
    }

    override fun read(reader: JsonReader): CommandExecutionEvent? {
        val element = JsonParser.parseReader(reader)
        if (element.isJsonNull) return null
        val json = element.asJsonObject
        return CommandExecutionEvent(
            id = json.get("id").asString,
            playerUUID = json.nullableString("player_uuid"),
            elevationId = json.get("elevation_id")?.takeUnless { it.isJsonNull }?.asLong,
            actorType = json.get("actor_type").asString,
            commandRoot = json.get("command_root").asString,
            commandInput = json.nullableString("command_input"),
            wasOp = json.get("was_op").asBoolean,
            outcome = json.get("outcome").asString,
            createdAt = json.get("created_at").asString,
        )
    }

    private fun nullableString(
        writer: JsonWriter,
        value: String?,
    ) {
        if (value == null) writer.nullValue() else writer.value(value)
    }

    private fun com.google.gson.JsonObject.nullableString(name: String): String? = get(name)?.takeUnless { it.isJsonNull }?.asString
}

data class CommandExecutionBatchRequest(
    val events: List<CommandExecutionEvent>,
)
