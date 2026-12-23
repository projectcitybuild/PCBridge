package com.projectcitybuild.pcbridge.core.observability.errors

import io.sentry.Sentry
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class SentryProviderTest {
    private val sentryClient = mock<SentryClient>()

    @Test
    fun `does not start or stop Sentry without a DSN`() = runTest {
        val provider = provider(dsn = "")

        provider.init()
        provider.close()

        verify(sentryClient, never()).init(any(), any(), anyOrNull())
        verify(sentryClient, never()).close()
    }

    @Test
    fun `sends errors only while Sentry is enabled`() {
        val provider = provider(dsn = "https://public@example.test/42")
        val discarded = IllegalStateException("discarded")
        val captured = IllegalStateException("captured")

        whenever(sentryClient.isEnabled()).thenReturn(false)
        provider.report(discarded)
        whenever(sentryClient.isEnabled()).thenReturn(true)
        provider.report(captured)

        verify(sentryClient, never()).captureException(discarded)
        verify(sentryClient).captureException(captured)
    }

    /**
     * A thread that continues to run keeps the old engine in memory after a hot
     * reload. This test also fails when an update of Sentry changes the cache.
     */
    @Test
    fun `close stops the thread that finds the hostname for the logs`() {
        val client = SentryClient()
        // Nothing listens on this port.
        client.init(dsn = "http://key@127.0.0.1:1/1", environment = "test", traceSampleRate = null)
        Sentry.logger().info("test")
        val threads = Thread.getAllStackTraces().keys.filter { it.name.startsWith("SentryHostnameCache") }
        assertFalse(threads.isEmpty())

        client.close()

        threads.forEach { it.join(5_000) }
        assertFalse(threads.any { it.isAlive })
    }

    private fun provider(dsn: String) = SentryProvider(
        dsn = dsn,
        environment = "test",
        traceSampleRate = null,
        sentryClient = sentryClient,
    )
}
