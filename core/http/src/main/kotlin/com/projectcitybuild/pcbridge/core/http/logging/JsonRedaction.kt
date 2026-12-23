package com.projectcitybuild.pcbridge.core.http.logging

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive

internal const val REDACTED = "[redacted]"

private const val UNREADABLE_JSON = "[JSON that could not be read]"

private val SENSITIVE_FIELDS = setOf(
    "code",
    "email",
    "email_change_requests",
    "ip",
    "ip_address",
    "token",
)

/**
 * Replaces the values of sensitive fields in [body], at all levels.
 *
 * Text that is not a JSON object or array does not change. JSON that is not
 * complete or not correct is omitted, because its fields cannot be found.
 */
internal fun redactJsonFields(body: String): String {
    val start = body.firstOrNull { !it.isWhitespace() }
    if (start != '{' && start != '[') return body

    return try {
        JsonParser.parseString(body).also(::redact).toString()
    } catch (_: JsonParseException) {
        UNREADABLE_JSON
    }
}

private fun redact(element: JsonElement) {
    when (element) {
        is JsonArray -> element.forEach(::redact)
        is JsonObject -> element.entrySet().forEach { entry ->
            if (entry.value.isJsonNull) return@forEach
            if (entry.key.lowercase() in SENSITIVE_FIELDS) {
                entry.setValue(JsonPrimitive(REDACTED))
            } else {
                redact(entry.value)
            }
        }
    }
}
