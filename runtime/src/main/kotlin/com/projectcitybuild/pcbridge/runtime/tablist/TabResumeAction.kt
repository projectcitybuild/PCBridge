package com.projectcitybuild.pcbridge.runtime.tablist

import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import org.bukkit.entity.Player

/**
 * Renders the tab list of each online player after a hot reload. Players can
 * join and leave while no engine is active, thus the number of players in the
 * tab list is possibly not correct. A player who joined in that time has the
 * default tab list.
 */
class TabResumeAction(
    private val tabRenderer: TabRenderer,
) : OnlinePlayerResumeAction {
    override suspend fun resume(player: Player) {
        tabRenderer.updatePlayerName(player)
        tabRenderer.updateHeaderAndFooter(player)
    }
}
