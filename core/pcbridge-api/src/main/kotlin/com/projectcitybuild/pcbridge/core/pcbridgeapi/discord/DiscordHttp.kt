package com.projectcitybuild.pcbridge.core.pcbridgeapi.discord

import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import com.projectcitybuild.pcbridge.core.pcbridgeapi.discord.services.DiscordHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.releaseResources
import io.opentelemetry.api.OpenTelemetry
import okhttp3.OkHttpClient

class DiscordHttp(
    private val logger: StructuredLoggingInterceptor?,
    private val openTelemetry: OpenTelemetry,
) : AutoCloseable {
    private val baseClient = OkHttpClient()

    private val client by lazy {
        DiscordClientFactory(
            logger = logger,
            openTelemetry = openTelemetry,
            baseClient = baseClient,
        ).build()
    }

    val discord
        get() = DiscordHttpService(client)

    /**
     * Releases the threads and connections. Call this when the engine stops.
     */
    override fun close() = baseClient.releaseResources()
}
