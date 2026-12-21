package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.paperplugin.LoaderMessages
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent

/**
 * Refuses connections while no engine is active.
 *
 * The engine checks bans and maintenance mode when a player connects. During a
 * engine swap, no engine can do these checks. Thus the loader refuses the
 * connection, and the player can try again after the swap.
 */
class EngineConnectionGuard(
    private val isEngineActive: () -> Boolean,
) : Listener {
    @EventHandler(priority = EventPriority.LOWEST)
    fun onPreLogin(event: AsyncPlayerPreLoginEvent) {
        if (isEngineActive()) return

        event.disallow(
            AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
            LoaderMessages.connectionsPaused(),
        )
    }
}
