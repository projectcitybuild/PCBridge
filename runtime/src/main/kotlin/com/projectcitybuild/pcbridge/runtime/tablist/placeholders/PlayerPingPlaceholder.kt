package com.projectcitybuild.pcbridge.runtime.tablist.placeholders

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.runtime.tablist.TabPlaceholder
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/**
 * No event occurs when the ping changes. Thus [com.projectcitybuild.pcbridge.runtime.tablist.PlayerPingUpdater]
 * updates it.
 */
class PlayerPingPlaceholder : TabPlaceholder {
    override val placeholder: String = "ping"

    override suspend fun value(player: Player): Component = l10n.tablist.playerPing(player.ping)
}
