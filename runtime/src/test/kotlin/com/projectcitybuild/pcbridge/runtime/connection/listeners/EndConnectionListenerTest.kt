package com.projectcitybuild.pcbridge.runtime.connection.listeners

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionLifecycleService
import kotlinx.coroutines.runBlocking
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class EndConnectionListenerTest {
    @Test
    fun `delegates player quit to connection lifecycle service`() = runBlocking {
        val connectionLifecycle = mock<ConnectionLifecycleService>()
        val player = mock<Player>()
        val event = mock<PlayerQuitEvent>()
        whenever(event.player).thenReturn(player)

        val listener = EndConnectionListener(
            connectionLifecycle = connectionLifecycle,
            errorTracker = ErrorTracker(mock<SentryProvider>()),
        )

        listener.onPlayerQuit(event)

        verify(connectionLifecycle).endConnection(player)
    }
}
