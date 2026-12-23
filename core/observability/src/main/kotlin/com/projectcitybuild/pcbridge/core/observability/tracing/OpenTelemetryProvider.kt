package com.projectcitybuild.pcbridge.core.observability.tracing

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.autoconfigure.AutoConfiguredOpenTelemetrySdk

class OpenTelemetryProvider : AutoCloseable {
    // / See https://docs.sentry.io/platforms/java/opentelemetry/setup/agentless/
    private val otel = AutoConfiguredOpenTelemetrySdk
        .builder()
        .setResultAsGlobal()
        // The JVM keeps a shutdown hook until the server stops, and the hook keeps
        // the engine in memory after a hot reload. [close] stops the SDK.
        .disableShutdownHook()
        .addPropertiesSupplier {
            mapOf(
                "otel.logs.exporter" to "none",
                "otel.metrics.exporter" to "none",
                "otel.traces.exporter" to "none",
            )
        }.build()

    init {
        logSync.info { "OpenTelemetry initialized" }
    }

    val sdk: OpenTelemetrySdk
        get() = otel.openTelemetrySdk

    /**
     * Stops the SDK. Call this when the engine that owns this provider unloads.
     */
    override fun close() {
        otel.openTelemetrySdk.close()
    }
}
