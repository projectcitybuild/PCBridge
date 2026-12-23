package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin

class DiscordBridgeLifecycle internal constructor(
    private val plugin: JavaPlugin,
    private val discordBridge: DiscordBridgeService,
    private val playerEventListener: DiscordPlayerEventListener,
    private val connectionDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BackgroundService {
    // Start first and stop last. The console channel then gets the logs of the
    // other services, and a slow connection to Discord does not delay their stop.
    override val priority = 100

    private var connection: Job? = null
    private var listenerRegistered = false

    override suspend fun start(reason: StartReason) {
        if (!discordBridge.start()) return

        plugin.server.pluginManager.registerEvents(playerEventListener, plugin)
        listenerRegistered = true

        // Do not wait for Discord: no engine is active in a hot reload until
        // all services started.
        connection = CoroutineScope(connectionDispatcher).launch {
            discordBridge.connect(
                onConnected = {
                    when (reason) {
                        StartReason.SERVER_START -> discordBridge.announceStarted()
                        // The server did not restart, thus do not announce it.
                        StartReason.ENGINE_SWAP -> discordBridge.continueStarted()
                    }
                },
            )
        }
    }

    override suspend fun stop(reason: ShutdownReason) {
        unregisterPlayerEvents()
        try {
            connection?.cancelAndJoin()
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
