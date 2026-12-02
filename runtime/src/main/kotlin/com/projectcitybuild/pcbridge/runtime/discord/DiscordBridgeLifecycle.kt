package com.projectcitybuild.pcbridge.runtime.discord

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin

class DiscordBridgeLifecycle internal constructor(
    private val plugin: JavaPlugin,
    private val discordBridge: DiscordBridgeService,
    private val playerEventListener: DiscordPlayerEventListener,
) : ShutdownAction {
    private var listenerRegistered = false

    suspend fun start() {
        logSync.info { "Starting native Discord bridge lifecycle" }
        discordBridge.start()
        discordBridge.announceStarted()
        if (discordBridge.playerEventsEnabled) {
            plugin.server.pluginManager.registerEvents(playerEventListener, plugin)
            listenerRegistered = true
        }
        logSync.info {
            "Native Discord bridge lifecycle startup returned " +
                "(player events enabled=${discordBridge.playerEventsEnabled})"
        }
    }

    override suspend fun onShutdown() {
        unregisterPlayerEvents()
        try {
            discordBridge.announceStopped()
        } finally {
            discordBridge.shutdown()
        }
    }

    private fun unregisterPlayerEvents() {
        if (!listenerRegistered) return
        HandlerList.unregisterAll(playerEventListener)
        listenerRegistered = false
    }
}
