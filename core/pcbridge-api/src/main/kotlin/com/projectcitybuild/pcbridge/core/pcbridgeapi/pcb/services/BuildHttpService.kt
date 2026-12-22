package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildPatchRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toPaginatedList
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
        }.toPaginatedList()
    }

    suspend fun get(id: Int) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getBuild(id)
        }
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
                MinecraftBuildStoreRequest(
                    playerUuid = playerUUID.toString(),
                    alias = playerAlias,
                    name = name,
                    world = world,
                    x = x,
                    y = y,
                    z = z,
                    pitch = pitch.toDouble(),
                    yaw = yaw.toDouble(),
                ),
            )
        }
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
                id,
                MinecraftBuildUpdateRequest(
                    playerUuid = playerUUID.toString(),
                    name = name,
                    world = world,
                    x = x,
                    y = y,
                    z = z,
                    pitch = pitch.toDouble(),
                    yaw = yaw.toDouble(),
                ),
            )
        }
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
                id,
                MinecraftBuildVoteStoreRequest(
                    playerUuid = playerUUID.toString(),
                ),
            )
        }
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
        }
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
                id,
                MinecraftBuildPatchRequest(
                    playerUuid = playerUUID.toString(),
                    name = name,
                    description = description,
                    lore = lore,
                ),
            )
        }
    }
}
