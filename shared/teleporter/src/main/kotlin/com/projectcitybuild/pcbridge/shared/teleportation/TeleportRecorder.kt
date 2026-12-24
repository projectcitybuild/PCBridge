package com.projectcitybuild.pcbridge.shared.teleportation

import org.bukkit.Location
import org.bukkit.entity.Player

/**
 * Records each successful teleport for the teleport history of the player.
 */
fun interface TeleportRecorder {
    suspend fun record(
        player: Player,
        from: Location,
        to: Location,
    )
}
