package com.projectcitybuild.pcbridge.features.homes.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.HomesMinecraftPlayerHomeLimit200Response

/**
 * @param current The number of homes that the player has.
 * @param max The number of homes that the player can have.
 * @param sources The number of homes that each source, such as a role, gives.
 */
data class HomeLimit(
    val current: Int,
    val max: Int,
    val sources: Map<String, Int>,
)

fun HomesMinecraftPlayerHomeLimit200Response.toDomain() = HomeLimit(
    current = current,
    max = max,
    sources = sources,
)
