package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toDomain
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class BuildHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun all(
        page: Int,
        size: Int,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getBuilds(page, size)
        }.toDomain()
    }

    suspend fun get(id: Int) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getBuild(id)
        }?.toDomain()
    }

    suspend fun names() = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getBuildNames()
        }
    }

    suspend fun create(
        playerUUID: UUID,
        playerAlias: String,
        name: String,
        world: String,
        x: Double,
        y: Double,
        z: Double,
        pitch: Float,
        yaw: Float,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().createBuild(
                playerUUID = playerUUID.toString(),
                playerAlias = playerAlias,
                name = name,
                world = world,
                x = x,
                y = y,
                z = z,
                pitch = pitch,
                yaw = yaw,
            )
        }.toDomain()
    }

    suspend fun update(
        id: Int,
        playerUUID: UUID,
        name: String,
        world: String,
        x: Double,
        y: Double,
        z: Double,
        pitch: Float,
        yaw: Float,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().updateBuild(
                id = id,
                playerUUID = playerUUID.toString(),
                name = name,
                world = world,
                x = x,
                y = y,
                z = z,
                pitch = pitch,
                yaw = yaw,
            )
        }.toDomain()
    }

    suspend fun delete(
        id: Int,
        playerUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().deleteBuild(
                id = id,
                playerUUID = playerUUID.toString(),
            )
        }
    }

    suspend fun vote(
        id: Int,
        playerUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().buildVote(
                id = id,
                playerUUID = playerUUID.toString(),
            )
        }.toDomain()
    }

    suspend fun unvote(
        id: Int,
        playerUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().buildUnvote(
                id = id,
                playerUUID = playerUUID.toString(),
            )
        }.toDomain()
    }

    suspend fun set(
        id: Int,
        playerUUID: UUID,
        name: String?,
        description: String?,
        lore: String?,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().setBuildField(
                id = id,
                playerUUID = playerUUID.toString(),
                name = name,
                description = description,
                lore = lore,
            )
        }.toDomain()
    }
}
