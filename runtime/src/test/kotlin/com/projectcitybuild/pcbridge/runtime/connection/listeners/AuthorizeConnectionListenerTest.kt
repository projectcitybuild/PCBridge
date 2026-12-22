package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionPreAuthorizationCheck
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddleware
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.event.Event
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.InetAddress
import java.util.UUID

class AuthorizeConnectionListenerTest {
    private val uuid = UUID.randomUUID()
    private val connectionRepository = mock<ConnectionRepository>()
    private val middlewareChain = ConnectionMiddlewareChain()
    private val eventBroadcaster = mock<SpigotEventBroadcaster>()
    private val sentry = mock<SentryProvider>()
    private val event = mock<AsyncPlayerPreLoginEvent>().also {
        whenever(it.uniqueId).thenReturn(uuid)
        whenever(it.address).thenReturn(InetAddress.getLoopbackAddress())
    }

    private fun listener(vararg preAuthorizationChecks: ConnectionPreAuthorizationCheck) = AuthorizeConnectionListener(
        middlewareChain = middlewareChain,
        connectionRepository = connectionRepository,
        eventBroadcaster = eventBroadcaster,
        errorTracker = ErrorTracker(sentry),
        preAuthorizationChecks = preAuthorizationChecks.toList(),
    )

    @Test
    fun `permits an authorized player with their data`() = runTest {
        val playerData = apiPlayerData()
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = playerData))

        listener().handle(event)

        val broadcast = argumentCaptor<Event>()
        verify(eventBroadcaster).broadcast(broadcast.capture())
        val permitted = broadcast.firstValue as ConnectionPermittedEvent
        assertEquals(uuid, permitted.playerUUID)
        assertSame(playerData, permitted.playerData)
        verify(event, never()).disallow(any<AsyncPlayerPreLoginEvent.Result>(), any<Component>())
    }

    @Test
    fun `denies a local ban before remote authorization`() = runTest {
        val reason = Component.text("Local ban")
        val localBan = object : ConnectionPreAuthorizationCheck {
            override suspend fun check(
                uuid: UUID,
                ip: InetAddress,
            ) = ConnectionResult.Denied(reason)
        }

        listener(localBan).handle(event)

        verify(event).disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, reason)
        verify(connectionRepository, never()).auth(any(), anyOrNull())
        verify(eventBroadcaster, never()).broadcast(any())
    }

    @Test
    fun `denies a player whom a middleware denies`() = runTest {
        val reason = Component.text("Banned")
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = null))
        middlewareChain.register(
            object : ConnectionMiddleware {
                override suspend fun handle(
                    uuid: UUID,
                    ip: InetAddress,
                    authorization: MinecraftConnectionAuthData,
                ) = ConnectionResult.Denied(reason)
            },
        )

        listener().handle(event)

        verify(event).disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, reason)
        verify(eventBroadcaster, never()).broadcast(any())
    }

    @Test
    fun `denies login when authorization fails`() = runTest {
        val failure = IllegalStateException("API down")
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(failure)

        listener().handle(event)

        verify(event).disallow(
            AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
            l10n.connection.errorUnableToAuthConnection,
        )
        verify(eventBroadcaster, never()).broadcast(any())
        verify(sentry).report(failure)
    }

    @Test
    fun `denies login and propagates authorization cancellation without a report`() = runTest {
        val cancellation = CancellationException("authorization cancelled")
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(cancellation)

        val thrown = assertThrows<CancellationException> { listener().handle(event) }

        assertSame(cancellation, thrown)
        verify(event).disallow(
            AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
            l10n.connection.errorUnableToAuthConnection,
        )
        verify(sentry, never()).report(any())
    }
}
