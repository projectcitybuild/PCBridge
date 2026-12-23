package com.projectcitybuild.pcbridge.runtime.teleportation.events

import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.HandlerList
import org.bukkit.event.Event as SpigotEvent

/**
 * A player teleported, and their previous location must be saved.
 *
 * The player can already be at the destination. Use [previousLocation], not the
 * current location of the player.
 */
class PlayerPreTeleportEvent constructor(
    val player: Player,
    val previousLocation: Location,
) : SpigotEvent() {
    override fun getHandlers(): HandlerList {
        return HANDLERS
    }

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList() = HANDLERS
    }
}
