package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionPreAuthorizationCheck
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.InetAddress
import java.util.UUID

class AuthorizeConnectionListenerTest {
    @Test
    fun `denies a local ban before remote authorization`() = runBlocking {
        val connectionRepository = mock<ConnectionRepository>()
        val preAuthorizationCheck = mock<ConnectionPreAuthorizationCheck>()
        val reason = Component.text("Local ban")
        whenever(preAuthorizationCheck.check(any(), any()))
            .thenReturn(ConnectionResult.Denied(reason))
        val sentry = mock<SentryProvider>()
        val listener = AuthorizeConnectionListener(
            middlewareChain = mock<ConnectionMiddlewareChain>(),
            connectionRepository = connectionRepository,
            eventBroadcaster = mock<SpigotEventBroadcaster>(),
            errorTracker = ErrorTracker(sentry),
            preAuthorizationChecks = listOf(preAuthorizationCheck),
        )
        val event = mock<AsyncPlayerPreLoginEvent>()
        whenever(event.uniqueId).thenReturn(UUID.randomUUID())
        whenever(event.address).thenReturn(InetAddress.getLoopbackAddress())

        listener.handle(event)

        verify(event).disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, reason)
        verify(connectionRepository, never()).auth(any(), anyOrNull())
    }

    @Test
    fun `disallows login and propagates authorization cancellation without reporting it`() = runBlocking {
        val cancellation = CancellationException("authorization cancelled")
        val connectionRepository = mock<ConnectionRepository>()
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(cancellation)
        val sentry = mock<SentryProvider>()
        val listener = AuthorizeConnectionListener(
            mock<ConnectionMiddlewareChain>(),
            connectionRepository,
            mock<SpigotEventBroadcaster>(),
            ErrorTracker(sentry),
        )
        val event = mock<AsyncPlayerPreLoginEvent>()
        whenever(event.uniqueId).thenReturn(UUID.randomUUID())
        whenever(event.address).thenReturn(InetAddress.getLoopbackAddress())

        val thrown = assertThrows<CancellationException> {
            listener.handle(event)
        }

        assertSame(cancellation, thrown)
        verify(event).disallow(
            AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
            l10n.connection.errorUnableToAuthConnection,
        )
        verify(sentry, never()).report(cancellation)
    }
}
