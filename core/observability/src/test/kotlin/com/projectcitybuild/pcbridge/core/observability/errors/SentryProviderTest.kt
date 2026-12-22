package com.projectcitybuild.pcbridge.core.observability.errors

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
    fun `does not start or stop Sentry without a DSN`() {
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

    private fun provider(dsn: String) = SentryProvider(
        dsn = dsn,
        environment = "test",
        traceSampleRate = null,
        sentryClient = sentryClient,
    )
}
