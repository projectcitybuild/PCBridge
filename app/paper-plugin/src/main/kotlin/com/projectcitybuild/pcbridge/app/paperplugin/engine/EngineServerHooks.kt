package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.paperplugin.coroutines.TrackingMCCoroutine
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.java.JavaPlugin

/**
 * Server state that an engine registers with the plugin.
 */
interface EngineServerHooks {
    /**
     * Removes all listeners, tasks, services and coroutines that the plugin
     * owns, except the listeners of the loader. Call this after an engine
     * stops, before the next engine starts.
     */
    fun reset()

    /**
     * Sends the command tree to all online players again, because the
     * requirements of the commands can be different in the new engine.
     */
    fun refreshCommands()
}

/**
 * @param loaderListeners The listeners of the loader. [reset] does not remove
 * them.
 */
class BukkitEngineServerHooks(
    private val plugin: JavaPlugin,
    private val loaderListeners: Set<Listener>,
) : EngineServerHooks {
    override fun reset() {
        val server = plugin.server

        HandlerList
            .getRegisteredListeners(plugin)
            .map { it.listener }
            .filter { listener -> loaderListeners.none { it === listener } }
            .distinct()
            .forEach(HandlerList::unregisterAll)
        if (!TrackingMCCoroutine.endSession(plugin)) {
            plugin.logger.warning("Could not end the coroutine session. Coroutines of the old engine can continue to run.")
        }
        // Cancel tasks after the coroutine session ends, because the session
        // schedules tasks when it cancels its coroutines.
        server.scheduler.cancelTasks(plugin)
        server.servicesManager.unregisterAll(plugin)
        server.messenger.unregisterIncomingPluginChannel(plugin)
        server.messenger.unregisterOutgoingPluginChannel(plugin)
    }

    override fun refreshCommands() {
        plugin.server.onlinePlayers.forEach { it.updateCommands() }
    }
}
