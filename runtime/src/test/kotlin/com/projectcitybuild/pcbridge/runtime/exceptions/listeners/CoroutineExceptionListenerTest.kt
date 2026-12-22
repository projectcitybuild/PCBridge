package com.projectcitybuild.pcbridge.runtime.exceptions.listeners

import com.github.shynixn.mccoroutine.bukkit.MCCoroutineExceptionEvent
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import kotlinx.coroutines.CancellationException
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class CoroutineExceptionListenerTest {
    private val plugin = pluginNamed("PCBridge")
    private val sentry = mock<SentryProvider>()
    private val listener = CoroutineExceptionListener(plugin, ErrorTracker(sentry))

    @Test
    fun `uncaught failure of this plugin is reported`() {
        val failure = IllegalStateException("failed")

        listener.onException(event(plugin, failure))

        verify(sentry).report(failure)
    }

    @Test
    fun `uncaught failure of a different plugin is not reported`() {
        listener.onException(event(pluginNamed("OtherPlugin"), IllegalStateException("failed")))

        verify(sentry, never()).report(any())
    }

    @Test
    fun `uncaught cancellation is not reported`() {
        listener.onException(event(plugin, CancellationException("cancelled")))

        verify(sentry, never()).report(any())
    }

    private fun pluginNamed(name: String) = mock<JavaPlugin>().also { whenever(it.name).thenReturn(name) }

    private fun event(
        source: JavaPlugin,
        failure: Throwable,
    ) = mock<MCCoroutineExceptionEvent>().also {
        whenever(it.plugin).thenReturn(source)
        whenever(it.exception).thenReturn(failure)
    }
}
