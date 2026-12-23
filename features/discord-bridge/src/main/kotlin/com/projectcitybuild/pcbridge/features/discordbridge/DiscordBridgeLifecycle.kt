package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin

class DiscordBridgeLifecycle internal constructor(
    private val plugin: JavaPlugin,
    private val discordBridge: DiscordBridgeService,
    private val playerEventListener: DiscordPlayerEventListener,
) : BackgroundService {
    // Start first and stop last. The console channel then gets the logs of the
    // other services, and a slow connection to Discord does not delay their stop.
    override val priority = 100

    private var listenerRegistered = false

    override suspend fun start(reason: StartReason) {
        logSync.info { "Starting native Discord bridge lifecycle" }
        discordBridge.start()
        when (reason) {
            StartReason.SERVER_START -> discordBridge.announceStarted()
            // The server did not restart, thus do not announce it.
            StartReason.ENGINE_SWAP -> discordBridge.continueStarted()
        }
        if (discordBridge.playerEventsEnabled) {
            plugin.server.pluginManager.registerEvents(playerEventListener, plugin)
            listenerRegistered = true
        }
        logSync.info {
            "Native Discord bridge lifecycle startup returned " +
                "(player events enabled=${discordBridge.playerEventsEnabled})"
        }
    }

    override suspend fun stop(reason: ShutdownReason) {
        unregisterPlayerEvents()
        try {
            if (reason == ShutdownReason.SERVER_STOP) {
                discordBridge.announceStopped()
            }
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
