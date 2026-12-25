package com.projectcitybuild.pcbridge.runtime.playername

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/**
 * Changes how the name of a player looks. Bind implementations to this interface.
 *
 * Do not change the letters of the name, because players use it to identify each
 * other.
 */
interface PlayerNameStyler {
    /**
     * Styles the name in the chat and in messages.
     */
    fun displayName(
        player: Player,
        name: Component,
    ): Component = name

    /**
     * Styles the name in the tab list. [name] is the display name.
     */
    fun tabName(
        player: Player,
        name: Component,
    ): Component = name
}
