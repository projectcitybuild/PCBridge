package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPermissionNodeData
import java.time.Instant
import java.time.OffsetDateTime

/**
 * A permission that a perk gives to the player.
 *
 * @param expiresAt The time when the player loses the permission, or null if it
 * is permanent.
 */
data class PurchasedPermission(
    val node: String,
    val expiresAt: Instant? = null,
)

fun MinecraftConnectionPermissionNodeData.toDomain() = PurchasedPermission(
    node = node,
    expiresAt = expiresAt?.let { OffsetDateTime.parse(it).toInstant() },
)
