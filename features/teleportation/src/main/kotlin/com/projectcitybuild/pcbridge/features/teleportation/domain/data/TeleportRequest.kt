package com.projectcitybuild.pcbridge.features.teleportation.domain.data

import java.time.Instant
import java.util.UUID

data class TeleportRequest(
    val requesterId: UUID,
    val requesterName: String,
    val targetId: UUID,
    val targetName: String,
    val createdAt: Instant,
    val expiresAt: Instant,
    val silent: Boolean,
    val direction: Direction,
    // If true, the requester cannot make a different request until this one ends.
    val blocksRequester: Boolean = true,
    // The player to go to. Only for a request with the direction SEND.
    val destinationId: UUID? = null,
    val destinationName: String? = null,
) {
    enum class Direction {
        // The requester goes to the target
        TO,

        // The target goes to the requester
        HERE,

        // The target goes to a third player. The requester only asks for it.
        SEND,
    }

    /**
     * The players in this request, with their names. The console is not a player.
     */
    val participants: Map<UUID, String>
        get() = buildMap {
            if (requesterId != CONSOLE_ID) put(requesterId, requesterName)
            put(targetId, targetName)
            if (destinationId != null && destinationName != null) put(destinationId, destinationName)
        }

    companion object {
        // The requester ID of a request that does not come from a player
        val CONSOLE_ID = UUID(0, 0)
    }
}
