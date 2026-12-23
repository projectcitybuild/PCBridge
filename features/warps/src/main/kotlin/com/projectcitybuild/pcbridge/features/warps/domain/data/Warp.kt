package com.projectcitybuild.pcbridge.features.warps.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData

data class Warp(
    val id: Int,
    val name: String,
    val world: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val pitch: Float,
    val yaw: Float,
)

fun MinecraftWarpData.toDomain() = Warp(
    id = id,
    name = name,
    world = world,
    x = x,
    y = y,
    z = z,
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
)
