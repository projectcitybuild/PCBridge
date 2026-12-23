package com.projectcitybuild.pcbridge.features.teleportation.domain.data

/**
 * The two locations of a teleport that a player can go to.
 */
enum class TeleportHistoryEnd {
    FROM,
    TO,
    ;

    val commandName: String
        get() = name.lowercase()
}
