package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin

class DiscordBridgeLifecycle internal constructor(
    private val plugin: JavaPlugin,
    private val discordBridge: DiscordBridgeService,
    private val playerEventListener: DiscordPlayerEventListener,
) : ShutdownAction {
    // Run last. The console channel then gets the logs of the other actions, and
    // a slow connection to Discord does not delay them.
    override val priority = 1_000

    private var listenerRegistered = false

    /**
     * @param announce Tells if the bridge sends the "server started" message.
     * An engine swap does not announce, because the server did not restart.
     */
    suspend fun start(announce: Boolean = true) {
        logSync.info { "Starting native Discord bridge lifecycle" }
        discordBridge.start()
        if (announce) {
            discordBridge.announceStarted()
        } else {
            discordBridge.continueStarted()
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

    override suspend fun onShutdown(reason: ShutdownReason) {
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
