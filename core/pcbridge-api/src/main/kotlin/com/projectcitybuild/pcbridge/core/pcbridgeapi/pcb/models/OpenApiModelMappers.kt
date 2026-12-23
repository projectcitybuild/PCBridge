package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConfigApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpIndex200Response
import kotlinx.serialization.json.Json

private val configJson = Json { ignoreUnknownKeys = true }

/**
 * All values of the generated config are optional. [RemoteConfigKeyValues]
 * supplies the default for each value that PCB does not send.
 */
fun MinecraftConfigApiData.toRemoteConfigVersion() = RemoteConfigVersion(
    version = checkNotNull(version) { "PCB config omitted version." },
    config = configJson.decodeFromString(
        // Gson omits null values, thus the decoder uses their defaults.
        Gson().toJson(checkNotNull(config) { "PCB config omitted config." }),
    ),
)

// The specification has a different type for each paginated response, and the
// types have no common interface.

fun MinecraftBuildIndex200Response.toPaginatedList() = PaginatedList<MinecraftBuildData>(
    data = data,
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)

fun MinecraftPlayerHomeIndex200Response.toPaginatedList() = PaginatedList<MinecraftHomeData>(
    data = data,
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)

fun MinecraftPlayerTeleportIndex200Response.toPaginatedList() = PaginatedList<MinecraftPlayerTeleportData>(
    data = data,
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)

fun MinecraftWarpIndex200Response.toPaginatedList() = PaginatedList<MinecraftWarpData>(
    data = data,
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)
