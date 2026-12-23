package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer

/**
 * @param lastSeenAt The time when the player was last online, or null if the
 * player did not connect before.
 * @param connectionFlagged True if staff must get an alert when the player
 * connects.
 */
data class PlayerProfile(
    val id: Int,
    val lastSeenAt: String? = null,
    val connectionFlagged: Boolean = false,
    val teleportMode: TeleportMode = TeleportMode.REQUEST,
)

fun MinecraftPlayer.toDomain() = PlayerProfile(
    id = id,
    lastSeenAt = lastSeenAt,
    connectionFlagged = connectionFlagged,
    teleportMode = teleportMode.toDomain(),
)
