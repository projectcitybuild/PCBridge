package com.projectcitybuild.pcbridge.platform.paper.listeners

import com.github.shynixn.mccoroutine.bukkit.registerSuspendingEvents
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.java.JavaPlugin

class SpigotListenerRegistry(
    private val plugin: JavaPlugin,
) {
    private val registeredListeners = mutableListOf<Listener>()

    fun register(vararg listeners: Listener) {
        logSync.debug { "Registering listeners" }

        val registered = mutableListOf<String>()
        listeners.forEach {
            val name = it::class.simpleName ?: it::class.java.simpleName
            logSync.trace { "Registering $name..." }
            plugin.server.pluginManager.registerSuspendingEvents(it, plugin)
            registeredListeners.add(it)
            registered.add(name)
        }
        logSync.info(
            "Listeners registered",
            mapOf(
                "listeners" to registered,
            ),
        )
    }

    /**
     * Unregisters the listeners that this registry registered.
     *
     * This function does not unregister other listeners of the plugin, such as
     * the listeners of the loader plugin.
     */
    fun unregisterAll() {
        registeredListeners.forEach { HandlerList.unregisterAll(it) }
        registeredListeners.clear()
        logSync.info { "Unregistered all listeners" }
    }
}
