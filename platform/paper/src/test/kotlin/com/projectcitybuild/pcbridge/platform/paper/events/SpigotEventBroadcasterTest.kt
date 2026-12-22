package com.projectcitybuild.pcbridge.platform.paper.events

import com.projectcitybuild.pcbridge.core.testsupport.RecordingDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.event.Event
import org.bukkit.plugin.PluginManager
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class SpigotEventBroadcasterTest {
    @Test
    fun `events are called on the minecraft dispatcher`() = runTest {
        val server = mock<Server>()
        val pluginManager = mock<PluginManager>()
        whenever(server.pluginManager).thenReturn(pluginManager)
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val event = mock<Event>()
        var dispatchesBeforeEvent = 0
        doAnswer { dispatchesBeforeEvent = dispatcher.dispatchCount }.whenever(pluginManager).callEvent(event)

        SpigotEventBroadcaster(server) { dispatcher }.broadcast(event)

        assertTrue(dispatchesBeforeEvent > 0)
    }
}
