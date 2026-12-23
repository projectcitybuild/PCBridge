package com.projectcitybuild.pcbridge.features.homes.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData

data class Home(
    val id: Int,
    val name: String,
    val world: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val pitch: Float,
    val yaw: Float,
)

fun MinecraftHomeData.toDomain() = Home(
    id = id,
    name = name,
    world = world,
    x = x,
    y = y,
    z = z,
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
)
