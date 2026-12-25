package com.projectcitybuild.pcbridge.features.homes.domain.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import java.util.UUID

data class Home(
    val id: Int,
    val name: String,
    val worldUuid: UUID,
    /** The name the web server has for the world, for when this server doesn't have it */
    val worldName: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val pitch: Float,
    val yaw: Float,
)

fun MinecraftHomeData.toDomain() = Home(
    id = id,
    name = name,
    worldUuid = UUID.fromString(worldUuid),
    worldName = worldName,
    x = x,
    y = y,
    z = z,
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
)
