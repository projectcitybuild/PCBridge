package com.projectcitybuild.pcbridge.core.observability.errors

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import io.sentry.Sentry
import io.sentry.SentryOpenTelemetryMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SentryClient {
    fun init(
        dsn: String,
        environment: String,
        traceSampleRate: Double?,
    ) {
        Sentry.init { options ->
            options.dsn = dsn
            options.environment = environment
            options.logs.isEnabled = true
            options.tracesSampleRate = traceSampleRate
            options.openTelemetryMode = SentryOpenTelemetryMode.AGENTLESS
        }
    }

    fun isEnabled() = Sentry.isEnabled()

    /**
     * Sends the events that wait, and stops Sentry. This blocks its thread.
     */
    fun close() {
        Sentry.flush(FLUSH_TIMEOUT.inWholeMilliseconds)
        // The executor of Sentry has tasks for later, thus Sentry always waits
        // for the full timeout. All events were sent, thus do not wait again.
        Sentry.getCurrentScopes().options.apply {
            shutdownTimeoutMillis = CLOSE_TIMEOUT.inWholeMilliseconds
            flushTimeoutMillis = CLOSE_TIMEOUT.inWholeMilliseconds
        }
        Sentry.close()
        stopHostnameCache()
    }

    /**
     * Stops the thread that finds the hostname for the logs. Sentry does not stop
     * it, and the thread keeps the engine in memory after a hot reload.
     */
    private fun stopHostnameCache() {
        try {
            val cacheClass = Class.forName("io.sentry.HostnameCache")
            val cache = cacheClass
                .getDeclaredField("INSTANCE")
                .apply { isAccessible = true }
                .get(null) ?: return
            cacheClass
                .getDeclaredMethod("close")
                .apply { isAccessible = true }
                .invoke(cache)
        } catch (failure: ReflectiveOperationException) {
            // A different version of Sentry can have a different field.
            logSync.warn(failure) { "Could not stop the hostname cache of Sentry. The engine can stay in memory after a hot reload." }
        }
    }

    fun captureException(throwable: Throwable) {
        Sentry.captureException(throwable)
    }

    private companion object {
        val FLUSH_TIMEOUT = 2.seconds
        val CLOSE_TIMEOUT = 100.milliseconds
    }
}

class SentryProvider(
    private val dsn: String,
    private val environment: String,
    private val traceSampleRate: Double?,
    private val sentryClient: SentryClient = SentryClient(),
) {
    fun init() {
        if (dsn.isEmpty()) {
            logSync.warn { "Sentry DSN not specified. Error reporting will not be available" }
            return
        }
        sentryClient.init(dsn, environment, traceSampleRate)
        logSync.info { "Sentry error reporting enabled" }
    }

    suspend fun close() {
        if (dsn.isEmpty()) return

        withContext(Dispatchers.IO) { sentryClient.close() }
        logSync.info { "Sentry error reporting disabled" }
    }

    fun report(throwable: Throwable) {
        if (!sentryClient.isEnabled()) {
            logSync.warn { "Sentry not enabled. Error will be discarded" }
            return
        }
        sentryClient.captureException(throwable)
    }
}
