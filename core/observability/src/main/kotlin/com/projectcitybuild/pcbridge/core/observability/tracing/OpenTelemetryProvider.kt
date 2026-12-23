package com.projectcitybuild.pcbridge.core.observability.tracing

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import io.opentelemetry.context.ContextStorage
import io.opentelemetry.context.internal.shaded.WeakConcurrentMap
import io.opentelemetry.sdk.OpenTelemetrySdk
import io.opentelemetry.sdk.autoconfigure.AutoConfiguredOpenTelemetrySdk
import io.sentry.opentelemetry.SentryContextStorage

class OpenTelemetryProvider : AutoCloseable {
    private val contextStorage = ReleasableContextStorage()

    init {
        // Do this before the SDK uses the storage. Each engine has its own copy
        // of OpenTelemetry, thus this does not affect a different engine.
        ContextStorage.addWrapper { SentryContextStorage(contextStorage) }
    }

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
        try {
            otel.openTelemetrySdk.close()
        } finally {
            stopSentrySpanCleaner()
            contextStorage.close()
        }
    }

    /**
     * Stops the thread that removes unused spans from the span storage of Sentry.
     *
     * Sentry starts this thread with the SDK, but has no function to stop it. The
     * thread keeps the engine in memory after a hot reload. Each engine has its
     * own copy of the storage, thus this does not affect the next engine.
     */
    private fun stopSentrySpanCleaner() {
        try {
            // This class is not on the compile classpath.
            val storageClass = Class.forName("io.sentry.opentelemetry.SentryWeakSpanStorage")
            val storage = storageClass.getMethod("getInstance").invoke(null)
            val spans = storageClass
                .getDeclaredField("sentrySpans")
                .apply { isAccessible = true }
                .get(storage) as WeakConcurrentMap<*, *>
            spans.cleanerThread.interrupt()
        } catch (failure: ReflectiveOperationException) {
            // A different version of Sentry can have a different field.
            logSync.warn(failure) { "Could not stop the span cleaner of Sentry. The engine can stay in memory after a hot reload." }
        }
    }
}
