package com.projectcitybuild.pcbridge.runtime.tablist

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.withContext
import org.bukkit.Server
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.seconds

/**
 * Renders the tab name of each player at an interval, because the name can
 * contain the ping.
 */
class PlayerPingUpdater(
    private val server: Server,
    private val tabRenderer: TabRenderer,
    private val timer: SpigotTimer,
    private val minecraftDispatcher: () -> CoroutineContext,
) : BackgroundService {
    override val priority = 400

    override suspend fun start(reason: StartReason) {
        timer.scheduleRepeating(
            identifier = "runtime:tab_player_ping",
            delay = INTERVAL,
            repeatingInterval = INTERVAL,
        ) {
            logSync.trace { "Updating all tab player pings" }

            withContext(minecraftDispatcher()) {
                server.onlinePlayers.forEach { tabRenderer.updatePlayerName(it) }
            }
        }
    }

    // The engine stops the timer.
    override suspend fun stop(reason: ShutdownReason) = Unit

    private companion object {
        val INTERVAL = 10.seconds
    }
}
