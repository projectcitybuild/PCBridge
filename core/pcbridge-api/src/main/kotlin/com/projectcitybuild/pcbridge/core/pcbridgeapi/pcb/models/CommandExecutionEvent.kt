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
    @SerializedName("world_uuid")
    val worldUUID: String? = null,
    @SerializedName("actor_type")
    val actorType: String,
    @SerializedName("command_root")
    val commandRoot: String,
    @SerializedName("command_input")
    val commandInput: String?,
    val x: Double? = null,
    val y: Double? = null,
    val z: Double? = null,
    val pitch: Float? = null,
    val yaw: Float? = null,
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
            writer.name("world_uuid")
            nullableString(writer, event.worldUUID)
            writer.name("actor_type").value(event.actorType)
            writer.name("command_root").value(event.commandRoot)
            writer.name("command_input")
            nullableString(writer, event.commandInput)
            writer.name("x")
            nullableDouble(writer, event.x)
            writer.name("y")
            nullableDouble(writer, event.y)
            writer.name("z")
            nullableDouble(writer, event.z)
            writer.name("pitch")
            nullableFloat(writer, event.pitch)
            writer.name("yaw")
            nullableFloat(writer, event.yaw)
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
            worldUUID = json.nullableString("world_uuid"),
            actorType = json.get("actor_type").asString,
            commandRoot = json.get("command_root").asString,
            commandInput = json.nullableString("command_input"),
            x = json.nullableDouble("x"),
            y = json.nullableDouble("y"),
            z = json.nullableDouble("z"),
            pitch = json.nullableFloat("pitch"),
            yaw = json.nullableFloat("yaw"),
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

    private fun nullableDouble(
        writer: JsonWriter,
        value: Double?,
    ) {
        if (value == null) writer.nullValue() else writer.value(value)
    }

    private fun nullableFloat(
        writer: JsonWriter,
        value: Float?,
    ) {
        if (value == null) writer.nullValue() else writer.value(value.toDouble())
    }

    private fun com.google.gson.JsonObject.nullableString(name: String): String? = get(name)?.takeUnless { it.isJsonNull }?.asString

    private fun com.google.gson.JsonObject.nullableDouble(name: String): Double? =
        get(name)?.takeUnless { it.isJsonNull }?.asDouble

    private fun com.google.gson.JsonObject.nullableFloat(name: String): Float? =
        get(name)?.takeUnless { it.isJsonNull }?.asFloat
}

data class CommandExecutionBatchRequest(
    val events: List<CommandExecutionEvent>,
)
