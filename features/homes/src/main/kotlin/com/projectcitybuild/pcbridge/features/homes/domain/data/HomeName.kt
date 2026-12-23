package com.projectcitybuild.pcbridge.features.homes.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeNameIndex200ResponseInner

/**
 * The name of a home, and the ID that the PCB API uses for it.
 */
data class HomeName(
    val id: Int,
    val name: String,
)

fun MinecraftPlayerHomeNameIndex200ResponseInner.toDomain() = HomeName(
    id = id,
    name = name,
)
