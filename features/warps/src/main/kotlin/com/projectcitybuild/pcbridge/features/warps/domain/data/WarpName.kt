package com.projectcitybuild.pcbridge.features.warps.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpNameIndex200ResponseInner

/**
 * The name of a warp, and the ID that the PCB API uses for it.
 */
data class WarpName(
    val id: Int,
    val name: String,
)

fun MinecraftWarpNameIndex200ResponseInner.toDomain() = WarpName(
    id = id,
    name = name,
)
