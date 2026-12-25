package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionCosmeticData
import java.time.Instant
import java.time.OffsetDateTime

/**
 * A cosmetic that the player can wear.
 *
 * @param id The ID in the cosmetic catalogue. The catalogue of this version
 * possibly does not contain it.
 * @param expiresAt The time when the player loses the cosmetic, or null if it is
 * permanent.
 */
data class OwnedCosmetic(
    val id: String,
    val expiresAt: Instant? = null,
) {
    fun isActiveAt(now: Instant) = expiresAt == null || now < expiresAt
}

fun MinecraftConnectionCosmeticData.toDomain() = OwnedCosmetic(
    id = id,
    expiresAt = expiresAt?.let { OffsetDateTime.parse(it).toInstant() },
)
