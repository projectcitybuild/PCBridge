package com.projectcitybuild.pcbridge.core.http.logging

import okhttp3.HttpUrl

private const val WEBHOOK_PATH = "/webhooks/"

/**
 * Returns the URL as text that is safe for logs and traces.
 *
 * The URL of a Discord webhook contains a token. A person who has the token can
 * send messages to the channel, thus this function hides all text after
 * `/webhooks/`.
 */
fun HttpUrl.toRedactedString(): String {
    val url = toString()
    if (WEBHOOK_PATH !in url) return url

    return url.substringBefore(WEBHOOK_PATH) + WEBHOOK_PATH + REDACTED
}
