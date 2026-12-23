package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.bukkit.Server
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Reports the players that are online to PCB at an interval. PCB keeps the
 * sessions of the reported players open, and closes a session when the
 * server stops reporting the player (for example, after a crash).
 *
 * The timer stops when the engine shuts down, and waits for a report that is
 * in progress.
 */
class OnlinePlayersReporter(
    private val server: Server,
    private val connectionRepository: ConnectionRepository,
    private val timer: SpigotTimer,
    private val minecraftDispatcher: () -> CoroutineContext,
) : BackgroundService {
    override val priority = 300

    override suspend fun start(reason: StartReason) {
        // Report immediately, because players stay online in a hot reload
        timer.scheduleRepeating(
            identifier = TIMER_ID,
            delay = Duration.ZERO,
            repeatingInterval = INTERVAL,
            work = ::report,
        )
    }

    // The engine stops the timer. Do not cancel the task here, because the timer
    // does not wait for a task that was cancelled.
    override suspend fun stop(reason: ShutdownReason) = Unit

    suspend fun report() {
        val uuids = withContext(minecraftDispatcher()) {
            server.onlinePlayers.map { it.uniqueId }
        }
        try {
            connectionRepository.reportOnline(uuids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Do not report to the error tracker: an outage of PCB makes an error at each interval.
            // The next report tries again.
            log.warn { "Could not report the online players (count: ${uuids.size}): ${e.message}" }
        }
    }

    companion object {
        private const val TIMER_ID = "connection:report_online_players"

        /** PCB thinks that a player is offline after 3 minutes without a report */
        val INTERVAL = 60.seconds
    }
}
