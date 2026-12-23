package com.projectcitybuild.pcbridge.features.watchdog.listeners

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.AlertReporter
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.java.JavaPlugin
import java.util.logging.Level

class FlaggedConnectionJoinListener(
    private val session: SessionStore,
    private val alertReporter: AlertReporter,
    private val plugin: JavaPlugin,
    private val errorTracker: ErrorTracker,
) : Listener,
    MissedJoinAction,
    LateAuthorizationAction {
    @EventHandler
    suspend fun onPlayerJoin(event: PlayerJoinEvent) = check(event.player)

    override suspend fun onMissedJoin(player: Player) = check(player)

    override suspend fun onLateAuthorization(player: Player) = check(player)

    private suspend fun check(player: Player) {
        val playerState = session.state.players[player.uniqueId]
            ?.syncedValue
            ?.player

        val isFlagged = playerState?.connectionFlagged == true
        if (!isFlagged) return

        try {
            alertReporter.alert(
                player,
                WatchdogAlert(
                    type = "player.connection_flagged",
                    detector = "watchdog.connection_flagged",
                    title = "Flagged player connected",
                    description = "A flagged player connected to the server.",
                    chatMessage = "Flagged player connected: ${player.name}.",
                    connectionFlagged = true,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            plugin.logger.log(Level.SEVERE, "Failed to report flagged player connection", failure)
            errorTracker.reportSafely(failure)
        }
    }
}
