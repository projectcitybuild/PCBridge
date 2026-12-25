package com.projectcitybuild.pcbridge.features.warps.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.WarpHttpService
import com.projectcitybuild.pcbridge.features.warps.domain.data.Warp
import com.projectcitybuild.pcbridge.features.warps.domain.data.WarpName
import com.projectcitybuild.pcbridge.features.warps.domain.data.toDomain
import org.bukkit.Location

class WarpRepository(
    private val warpHttpService: WarpHttpService,
) {
    private var cachedNames: MutableList<WarpName>? = null

    suspend fun names(): List<WarpName> {
        if (cachedNames != null) {
            return cachedNames!!
        }
        val names = warpHttpService.names().map { it.toDomain() }
        cachedNames = names.toMutableList()
        return names
    }

    suspend fun all(
        page: Int = 1,
        size: Int,
    ): PaginatedList<Warp> {
        return warpHttpService.all(
            page = page,
            size = size,
        ).map { it.toDomain() }
    }

    suspend fun all(): List<Warp> = warpHttpService.all().map { it.toDomain() }

    suspend fun get(name: String): Warp? {
        val nameList = names()
        val match = nameList.firstOrNull { it.name.equals(name, ignoreCase = true) }
        checkNotNull(match) { "Warp ($name) not found" }

        return warpHttpService.get(match.id)?.toDomain()
    }

    suspend fun create(
        name: String,
        location: Location,
    ): Warp {
        val warp =
            warpHttpService.create(
                name = name,
                worldUuid = location.world.uid,
                x = location.x,
                y = location.y,
                z = location.z,
                pitch = location.pitch,
                yaw = location.yaw,
            ).toDomain()
        cachedNames =
            names().toMutableList().also {
                val namedResource = namedResourceFromWarp(warp)
                if (!it.contains(namedResource)) {
                    it.add(namedResource)
                }
            }
        return warp
    }

    suspend fun move(
        name: String,
        location: Location,
    ): Warp {
        val warp = names().firstOrNull { it.name == name }
        checkNotNull(warp) { "Warp ($name) not found" }

        return warpHttpService.update(
            id = warp.id,
            name = name,
            worldUuid = location.world.uid,
            x = location.x,
            y = location.y,
            z = location.z,
            pitch = location.pitch,
            yaw = location.yaw,
        ).toDomain()
    }

    suspend fun rename(
        id: Int,
        newName: String,
    ): Warp {
        val warp = warpHttpService.get(id)?.toDomain()
        checkNotNull(warp) { "Warp not found" }

        val updatedWarp =
            warpHttpService.update(
                id = id,
                name = newName,
                worldUuid = warp.worldUuid,
                x = warp.x,
                y = warp.y,
                z = warp.z,
                pitch = warp.pitch,
                yaw = warp.yaw,
            ).toDomain()
        cachedNames =
            names().map {
                if (it.id == updatedWarp.id) {
                    namedResourceFromWarp(updatedWarp)
                } else {
                    it
                }
            }.toMutableList()

        return updatedWarp
    }

    suspend fun delete(name: String) {
        val nameList = names()
        val match = nameList.firstOrNull { it.name == name }
        checkNotNull(match) { "Warp ($name) not found" }

        warpHttpService.delete(id = match.id)
        cachedNames =
            nameList
                .filter { it.id != match.id }
                .toMutableList()
    }

    fun setNames(names: List<WarpName>) {
        cachedNames = names.toMutableList()
    }
}

private fun namedResourceFromWarp(warp: Warp) = WarpName(id = warp.id, name = warp.name)
