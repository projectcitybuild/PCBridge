package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin
import kotlin.time.Duration.Companion.seconds

class DiscordBridgeLifecycle internal constructor(
    private val plugin: JavaPlugin,
    private val discordBridge: DiscordBridgeService,
    private val playerEventListener: DiscordPlayerEventListener,
    private val connectionDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BackgroundService,
    EngineStateHandover {
    // Start first and stop last. The console channel then gets the logs of the
    // other services, and a slow connection to Discord does not delay their stop.
    override val priority = 100

    private var connection: Job? = null
    private var listenerRegistered = false

    /**
     * What the previous engine did not send.
     */
    private var previous: UnsentDiscordText? = null
    private var unsent: UnsentDiscordText? = null

    /**
     * True if a previous engine told Discord that the server started.
     */
    private var isStartAnnounced = false

    override val handoverKey = "discord-bridge.unsent.v1"

    // The console and the players make text until this service stops.
    override val exportsAfterShutdown = true

    override fun exportState(): String? = unsent?.serialize()

    override suspend fun restoreState(state: String) {
        previous = UnsentDiscordText.deserialize(state)
    }

    override suspend fun start(reason: StartReason) {
        // The previous engine gives no state if it was connected.
        isStartAnnounced = reason == StartReason.ENGINE_SWAP && previous?.isStartAnnounced != false
        if (!discordBridge.start(previous)) return
        previous = null

        plugin.server.pluginManager.registerEvents(playerEventListener, plugin)
        listenerRegistered = true

        // Do not wait for Discord: no engine is active in a hot reload until
        // all services started.
        connection = CoroutineScope(connectionDispatcher).launch {
            discordBridge.connect(
                onConnected = {
                    // The server does not restart in a hot reload, thus do not
                    // announce it again.
                    if (isStartAnnounced) discordBridge.continueStarted() else discordBridge.announceStarted()
                },
            )
        }
    }

    override suspend fun stop(reason: ShutdownReason) {
        unregisterPlayerEvents()
        try {
            if (reason == ShutdownReason.SERVER_STOP && isStartAnnounced) {
                // Discord shows that the server is online, thus try to connect
                // and send the message that the server stopped.
                withTimeoutOrNull(FINAL_CONNECTION_TIMEOUT) { connection?.join() }
            }
            connection?.cancelAndJoin()
            when (reason) {
                ShutdownReason.SERVER_STOP -> discordBridge.announceStopped()
                ShutdownReason.ENGINE_SWAP -> unsent = discordBridge.takeUnsent(isStartAnnounced)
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

    private companion object {
        val FINAL_CONNECTION_TIMEOUT = 3.seconds
    }
}
