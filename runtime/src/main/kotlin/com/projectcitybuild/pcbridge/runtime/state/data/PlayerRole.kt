package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData

/**
 * @param minecraftName The name of the permission group, or null if the role
 * does not have a group in the game.
 */
data class PlayerRole(
    val id: Int,
    val name: String,
    val minecraftName: String? = null,
    val minecraftHoverText: String? = null,
    val minecraftDisplayName: String? = null,
    val roleType: String? = null,
    val displayPriority: Int? = null,
)

fun MinecraftConnectionRoleData.toDomain() = PlayerRole(
    id = id,
    name = name,
    minecraftName = minecraftName,
    minecraftHoverText = minecraftHoverText,
    minecraftDisplayName = minecraftDisplayName,
    roleType = roleType,
    displayPriority = displayPriority,
)
