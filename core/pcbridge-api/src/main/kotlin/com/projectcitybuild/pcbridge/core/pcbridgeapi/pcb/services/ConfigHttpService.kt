package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import retrofit2.Retrofit

class ConfigHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun get(): RemoteConfigVersion = withContext(Dispatchers.IO) {
        val response = responseParser.parse(retrofit.pcb()::getConfig)
        val config = checkNotNull(response.config) { "PCB config response omitted config." }
        val version = checkNotNull(response.version) { "PCB config response omitted version." }

        RemoteConfigVersion(
            version = version,
            config =
                Json { ignoreUnknownKeys = true }.decodeFromString(
                    Gson().toJson(config).let(JsonParser::parseString).normalizeConfigNumbers().toString(),
                ),
        )
    }
}

private fun JsonElement.normalizeConfigNumbers(): JsonElement = when {
    isJsonObject -> JsonObject().also { normalized ->
        asJsonObject.entrySet().forEach { (key, value) ->
            normalized.add(key, value.normalizeConfigNumbers())
        }
    }
    isJsonArray -> JsonArray().also { normalized ->
        asJsonArray.forEach { normalized.add(it.normalizeConfigNumbers()) }
    }
    isJsonPrimitive && asJsonPrimitive.isNumber -> {
        val value = asDouble
        if (
            value.isFinite() &&
            value % 1.0 == 0.0 &&
            value >= Long.MIN_VALUE.toDouble() &&
            value < Long.MAX_VALUE.toDouble()
        ) {
            JsonPrimitive(value.toLong())
        } else {
            this
        }
    }
    else -> this
}
