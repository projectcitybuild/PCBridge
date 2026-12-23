package com.projectcitybuild.pcbridge.features.builds.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData

data class Build(
    val id: Int,
    val name: String,
    val description: String?,
    val lore: String?,
    val votes: Int,
    val ownerName: String?,
    val world: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val pitch: Float,
    val yaw: Float,
)

fun MinecraftBuildData.toDomain() = Build(
    id = id,
    name = name,
    description = description,
    lore = lore,
    votes = votes,
    ownerName = player?.alias,
    world = world,
    x = x,
    y = y,
    z = z,
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
)
