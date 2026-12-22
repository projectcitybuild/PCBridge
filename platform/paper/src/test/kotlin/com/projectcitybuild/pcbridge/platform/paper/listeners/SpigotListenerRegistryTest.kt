package com.projectcitybuild.pcbridge.platform.paper.listeners

import com.github.shynixn.mccoroutine.bukkit.registerSuspendingEvents
import org.bukkit.Server
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.RegisteredListener
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class SpigotListenerRegistryTest {
    private val plugin = mock<JavaPlugin>()
    private val pluginManager = mock<PluginManager>()

    @AfterEach
    fun tearDown() {
        TestEvent.handlerList.registeredListeners.forEach { TestEvent.handlerList.unregister(it) }
    }

    @Test
    fun `unregister all keeps the listeners that the loader registered for the same plugin`() {
        val server = mock<Server>()
        whenever(plugin.server).thenReturn(server)
        whenever(server.pluginManager).thenReturn(pluginManager)
        val loaderListener = object : Listener {}
        val first = object : Listener {}
        val second = object : Listener {}
        addToHandlerList(loaderListener)
        val registry = SpigotListenerRegistry(plugin)

        mockStatic(Class.forName("com.github.shynixn.mccoroutine.bukkit.MCCoroutineKt")).use { mccoroutine ->
            listOf(first, second).forEach { listener ->
                mccoroutine
                    .`when`<Unit> { pluginManager.registerSuspendingEvents(listener, plugin) }
                    .thenAnswer { addToHandlerList(listener) }
            }
            registry.register(first, second)
        }
        assertEquals(setOf(loaderListener, first, second), registeredListeners())

        registry.unregisterAll()

        assertEquals(setOf(loaderListener), registeredListeners())
    }

    private fun registeredListeners() = TestEvent.handlerList.registeredListeners.map { it.listener }.toSet()

    private fun addToHandlerList(listener: Listener) = TestEvent.handlerList.register(
        RegisteredListener(listener, { _, _ -> }, EventPriority.NORMAL, plugin, false),
    )

    private class TestEvent : Event() {
        override fun getHandlers() = handlerList

        companion object {
            val handlerList = HandlerList()
        }
    }
}
