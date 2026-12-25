package com.projectcitybuild.pcbridge.runtime.chat

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/**
 * Changes the icon that is before a player in the chat. Bind implementations to
 * this interface.
 */
interface ChatIconStyler {
    /**
     * @param icon The current icon. Its hover text stays on the result.
     * @return the icon to show, or null to make no change. A player without
     * badges has an icon only if there is a change.
     */
    fun chatIcon(
        player: Player,
        icon: Component,
    ): Component?
}
