package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerOpElevation
import java.time.Duration
import java.time.Instant

data class OpElevation(
    val id: Int,
    val playerId: Int,
    val reason: String,
    val startedAt: Instant,
    val endsAt: Instant,
) {
    fun remainingAt(now: Instant): Duration? {
        val remaining = Duration.between(now, endsAt)
        return remaining.takeIf { it.isPositive }
    }

    fun isActiveAt(now: Instant): Boolean = remainingAt(now) != null
}

fun PlayerOpElevation.toDomain() = OpElevation(
    id = id,
    playerId = playerId,
    reason = reason,
    startedAt = Instant.parse(startedAt),
    endsAt = Instant.parse(endedAt),
)
