package com.projectcitybuild.pcbridge.core.pcbridgeapi.playerdb

import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.playerdb.services.PlayerDbMinecraftService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.releaseResources
import io.opentelemetry.api.OpenTelemetry
import okhttp3.OkHttpClient

class PlayerDbHttp(
    private val baseURL: String = "https://playerdb.co/api/",
    private val logger: StructuredLoggingInterceptor?,
    private val openTelemetry: OpenTelemetry,
    private val userAgent: String,
) : AutoCloseable {
    private val baseClient = OkHttpClient()

    private val client by lazy {
        PlayerDbClientFactory(
            baseUrl = baseURL,
            logger = logger,
            openTelemetry = openTelemetry,
            userAgent = userAgent,
            baseClient = baseClient,
        ).build()
    }

    private val responseParser: ResponseParser
        get() = ResponseParser()

    val minecraft
        get() = PlayerDbMinecraftService(client, responseParser)

    /**
     * Releases the threads and connections. Call this when the engine stops.
     */
    override fun close() = baseClient.releaseResources()
}
