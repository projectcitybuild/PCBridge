package com.projectcitybuild.pcbridge.platform.paper.teleportation

import org.bukkit.Location
import org.bukkit.entity.Player

/**
 * Shows something to other players when a player teleports. Bind implementations
 * to this interface.
 *
 * [PlayerTeleporter] does not call this for a teleport without a sound, because
 * other players must not notice it. For example, the silent teleport of staff.
 */
fun interface TeleportObserver {
    /**
     * Runs on the main thread, after the player arrived at [to].
     */
    fun onTeleported(
        player: Player,
        from: Location,
        to: Location,
    )
}
