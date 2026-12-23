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
) {
    enum class Direction {
        TO,
        HERE,
    }
}
