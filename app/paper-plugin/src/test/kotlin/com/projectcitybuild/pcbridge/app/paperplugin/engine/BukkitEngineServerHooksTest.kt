package com.projectcitybuild.pcbridge.app.paperplugin.engine

import org.bukkit.Server
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.RegisteredListener
import org.bukkit.plugin.ServicesManager
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.plugin.messaging.Messenger
import org.bukkit.scheduler.BukkitScheduler
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.logging.Logger

class BukkitEngineServerHooksTest {
    private val scheduler = mock<BukkitScheduler>()
    private val plugin = mock<JavaPlugin>()

    @AfterEach
    fun tearDown() {
        TestEvent.handlerList.registeredListeners.forEach { TestEvent.handlerList.unregister(it) }
    }

    @Test
    fun `reset removes what the old engine registered and keeps the connection guard`() {
        val server = mock<Server> {
            on { scheduler } doReturn scheduler
            on { servicesManager } doReturn mock<ServicesManager>()
            on { messenger } doReturn mock<Messenger>()
        }
        whenever(plugin.server).thenReturn(server)
        whenever(plugin.logger).thenReturn(Logger.getAnonymousLogger().apply { useParentHandlers = false })
        val connectionGuard = EngineConnectionGuard(isEngineActive = { false })
        val engineListener = object : Listener {}
        val otherPluginListener = object : Listener {}
        register(connectionGuard, plugin)
        register(engineListener, plugin)
        register(otherPluginListener, mock<JavaPlugin>())

        BukkitEngineServerHooks(plugin, loaderListeners = setOf(connectionGuard)).reset()

        assertEquals(
            setOf(connectionGuard, otherPluginListener),
            TestEvent.handlerList.registeredListeners.map { it.listener }.toSet(),
        )
        verify(scheduler).cancelTasks(plugin)
    }

    private fun register(
        listener: Listener,
        owner: JavaPlugin,
    ) = TestEvent.handlerList.register(
        RegisteredListener(listener, { _, _ -> }, EventPriority.NORMAL, owner, false),
    )

    private class TestEvent : Event() {
        override fun getHandlers() = handlerList

        companion object {
            val handlerList = HandlerList()
        }
    }
}
