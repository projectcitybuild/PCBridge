package com.projectcitybuild.pcbridge.features.worlds.domain.services

import java.util.UUID
import kotlin.time.Duration

/**
 * The world border fills that one engine gives to the next engine.
 */
internal data class FillHandover(
    val previews: List<Preview>,
    val running: List<Running>,
) {
    data class Preview(
        val playerId: UUID,
        val worldId: UUID,
        val chunkCountUpperBound: Long,
        val remaining: Duration,
    )

    data class Running(
        val worldId: UUID,
        val ownerId: UUID,
        val chunkCountUpperBound: Long,
        val checked: Long,
        val generated: Long,
    )
}
