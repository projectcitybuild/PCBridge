package com.projectcitybuild.pcbridge.core.observability.tracing

import io.opentelemetry.api.GlobalOpenTelemetry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class OpenTelemetryProviderTest {
    // The other tests use the same JVM, thus the same global instance.
    @BeforeEach
    @AfterEach
    fun resetGlobalInstance() = GlobalOpenTelemetry.resetForTest()

    /**
     * A thread that continues to run keeps the old engine in memory after a hot
     * reload. This test also fails when an update of Sentry changes the storage.
     */
    @Test
    fun `close stops the threads that the SDK started`() {
        // TestRun also makes an SDK. The two SDKs use the same span cleaner.
        val otherProcessors = threads("BatchSpanProcessor")
        val provider = OpenTelemetryProvider()
        val started = threads("BatchSpanProcessor") - otherProcessors + threads("weak-ref-cleaner")
        assertEquals(2, started.size, "$started")

        provider.close()

        started.forEach { it.join(5_000) }
        assertFalse(started.any { it.isAlive }, "$started")
    }

    private fun threads(namePrefix: String): Set<Thread> = Thread
        .getAllStackTraces()
        .keys
        .filter { it.name.startsWith(namePrefix) }
        .toSet()
}
