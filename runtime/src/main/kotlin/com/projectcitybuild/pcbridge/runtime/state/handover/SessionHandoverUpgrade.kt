package com.projectcitybuild.pcbridge.runtime.state.handover

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Changes a version 2 document to the version 3 format. This lets the players
 * keep their sessions when a version 2 engine is replaced.
 *
 * Version 2 wrote each API model as a string that contains JSON, with the field
 * names of the API. It also wrote the account, which is not necessary.
 *
 * The field names here are fixed. Do not change them when the API or the
 * session types change.
 */
internal fun upgradeFromVersion2(document: JsonObject): JsonObject {
    val players = document["players"]?.jsonArray.orEmpty().map { player ->
        player.jsonObject.replace("synced", ::upgradeSynced)
    }
    return JsonObject(
        document + mapOf(
            "version" to JsonPrimitive(3),
            "players" to JsonArray(players),
        ),
    )
}

/**
 * Changes a version 3 document to the version 4 format, which adds the teleport
 * mode. A version 3 engine did not know the mode, thus the player must accept
 * requests until the next connection or sync.
 */
internal fun upgradeFromVersion3(document: JsonObject): JsonObject {
    val players = document["players"]?.jsonArray.orEmpty().map { player ->
        player.jsonObject.replace("synced") { synced ->
            synced.jsonObject.replace("player") { profile ->
                JsonObject(profile.jsonObject + ("teleportMode" to JsonPrimitive("REQUEST")))
            }
        }
    }
    return JsonObject(
        document + mapOf(
            "version" to JsonPrimitive(4),
            "players" to JsonArray(players),
        ),
    )
}

private fun upgradeSynced(synced: JsonElement): JsonElement = JsonObject(synced.jsonObject - "account")
    .replace("player") { it.unwrap(PLAYER_FIELDS) }
    .replace("roles") { roles -> JsonArray(roles.jsonArray.map { it.unwrap(ROLE_FIELDS) }) }
    .replace("badges") { badges -> JsonArray(badges.jsonArray.map { it.unwrap(BADGE_FIELDS) }) }

private fun JsonObject.replace(
    key: String,
    transform: (JsonElement) -> JsonElement,
): JsonObject {
    val value = this[key]
    if (value == null || value is JsonNull) return this
    return JsonObject(this + (key to transform(value)))
}

private fun JsonElement.unwrap(fields: Map<String, String>): JsonObject {
    val model = Json.parseToJsonElement(jsonPrimitive.content).jsonObject
    return JsonObject(
        fields.mapNotNull { (from, to) -> model[from]?.let { to to it } }.toMap(),
    )
}

private val PLAYER_FIELDS = mapOf(
    "id" to "id",
    "last_seen_at" to "lastSeenAt",
    "connection_flagged" to "connectionFlagged",
)

private val ROLE_FIELDS = mapOf(
    "id" to "id",
    "name" to "name",
    "minecraft_name" to "minecraftName",
    "minecraft_hover_text" to "minecraftHoverText",
    "minecraft_display_name" to "minecraftDisplayName",
    "role_type" to "roleType",
    "display_priority" to "displayPriority",
)

private val BADGE_FIELDS = mapOf(
    "display_name" to "displayName",
    "unicode_icon" to "unicodeIcon",
)
