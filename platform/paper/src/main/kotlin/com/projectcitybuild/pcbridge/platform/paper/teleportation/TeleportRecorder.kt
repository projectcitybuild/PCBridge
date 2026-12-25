package com.projectcitybuild.pcbridge.platform.paper.teleportation

import org.bukkit.Location
import org.bukkit.entity.Player

/**
 * Records each successful teleport. Bind implementations to this interface.
 */
fun interface TeleportRecorder {
    suspend fun record(
        player: Player,
        from: Location,
        to: Location,
    )
}
