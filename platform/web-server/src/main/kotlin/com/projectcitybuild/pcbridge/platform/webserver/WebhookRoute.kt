package com.projectcitybuild.pcbridge.platform.webserver

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent

/**
 * A webhook that the server accepts. Bind implementations to this interface in
 * the Koin module of the feature.
 *
 * The server does the authentication and sends the response, thus a route
 * cannot accept a request that does not have the token.
 */
interface WebhookRoute {
    /**
     * The path of the URL, without a slash at the start. Two routes cannot have
     * the same path.
     */
    val path: String

    /**
     * Changes the body of the request to an event. If this function throws, the
     * server responds with 400 (Bad Request).
     */
    fun parse(body: JsonElement): WebhookEvent
}

@PublishedApi
internal val webhookGson = Gson()

/**
 * Gson does not make sure that the necessary fields are there. The fields that
 * are not in the body are null, also if their type does not permit null.
 */
inline fun <reified T : Any> JsonElement.decode(): T {
    val decoded: T? = webhookGson.fromJson(this, object : TypeToken<T>() {}.type)
    return requireNotNull(decoded) { "The body is empty" }
}
