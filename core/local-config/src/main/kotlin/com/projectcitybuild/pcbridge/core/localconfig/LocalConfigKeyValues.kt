@file:Suppress("ktlint:standard:max-line-length")

package com.projectcitybuild.pcbridge.core.localconfig

import com.google.gson.annotations.SerializedName
import kotlinx.serialization.Serializable

/**
 * Key-values for the plugin configured through the local filesystem
 */
@Serializable
data class LocalConfigKeyValues(
    val environment: Environment,
    val api: Api,
    val webServer: WebServer,
    val observability: Observability,
    val discord: Discord,
    val teleportationEnabled: Boolean = false,
    val afkEnabled: Boolean = false,
    val votifier: Votifier = Votifier.default(),
) {
    @Serializable
    data class Api(
        val token: String,
        val baseUrl: String,
        val logLevel: LogLevel,
    ) {
        @Serializable
        enum class LogLevel {
            @SerializedName("none")
            None,

            @SerializedName("trace")
            Trace,

            @SerializedName("debug")
            Debug,

            @SerializedName("info")
            Info,
            ;

            val enabled: Boolean
                get() = this != None
        }
    }

    @Serializable
    data class WebServer(
        val host: String,
        val port: Int,
        val token: String,
    )

    @Serializable
    data class Observability(
        val sentryDsn: String,
        val traceSampleRate: Double?,
    )

    @Serializable
    data class Discord(
        val contentAlertWebhook: String = "",
        val botToken: String = "",
        val channels: Channels = Channels(),
        val console: Console = Console(),
    ) {
        @Serializable
        data class Channels(
            val chat: String = "",
            val console: String = "",
        )

        @Serializable
        data class Console(
            val refreshRateSeconds: Double = 1.5,
            val levels: List<String> = listOf("info", "warn", "error"),
        )
    }

    @Serializable
    data class Votifier(
        val enabled: Boolean = false,
        val host: String? = "0.0.0.0",
        val port: Int = 8192,
        val token: String? = "REPLACE_WITH_A_RANDOM_SECRET",
    ) {
        companion object
    }
}

fun LocalConfigKeyValues.Companion.default() = LocalConfigKeyValues(
    environment = Environment.DEV,
    api = LocalConfigKeyValues.Api(
        token = "pcbridge_local",
        baseUrl = "http://api.localhost/",
        logLevel = LocalConfigKeyValues.Api.LogLevel.Trace,
    ),
    webServer = LocalConfigKeyValues.WebServer(
        token = "REPLACE_WITH_A_RANDOM_SECRET",
        // Use 0.0.0.0 to publicly expose.
        host = "127.0.0.1",
        port = 8080,
    ),
    observability = LocalConfigKeyValues.Observability(
        sentryDsn = "",
        traceSampleRate = 1.0,
    ),
    discord = LocalConfigKeyValues.Discord(
        contentAlertWebhook = "",
    ),
    votifier = LocalConfigKeyValues.Votifier.default(),
)

fun LocalConfigKeyValues.Votifier.Companion.default() = LocalConfigKeyValues.Votifier()
