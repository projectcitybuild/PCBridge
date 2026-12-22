package com.projectcitybuild.pcbridge.features.warps.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.WarpHttpService
import org.bukkit.Location

class WarpRepository(
    private val warpHttpService: WarpHttpService,
) {
    private var cachedNames: MutableList<MinecraftWarpNameIndex200ResponseInner>? = null

    suspend fun names(): List<MinecraftWarpNameIndex200ResponseInner> {
        if (cachedNames != null) {
            return cachedNames!!
        }
        val names = warpHttpService.names()
        cachedNames = names.toMutableList()
        return names
    }

    suspend fun all(
        page: Int = 1,
        size: Int,
    ): PaginatedList<MinecraftWarpData> {
        return warpHttpService.all(
            page = page,
            size = size,
        )
    }

    suspend fun all(): List<MinecraftWarpData> = warpHttpService.all()

    suspend fun get(name: String): MinecraftWarpData? {
        val nameList = names()
        val match = nameList.firstOrNull { it.name.equals(name, ignoreCase = true) }
        checkNotNull(match) { "Warp ($name) not found" }

        return warpHttpService.get(match.id)
    }

    suspend fun create(
        name: String,
        location: Location,
    ): MinecraftWarpData {
        val warp =
            warpHttpService.create(
                name = name,
                world = location.world.name,
                x = location.x,
                y = location.y,
                z = location.z,
                pitch = location.pitch,
                yaw = location.yaw,
            )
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
    ): MinecraftWarpData {
        val warp = names().firstOrNull { it.name == name }
        checkNotNull(warp) { "Warp ($name) not found" }

        return warpHttpService.update(
            id = warp.id,
            name = name,
            world = location.world.name,
            x = location.x,
            y = location.y,
            z = location.z,
            pitch = location.pitch,
            yaw = location.yaw,
        )
    }

    suspend fun rename(
        id: Int,
        newName: String,
    ): MinecraftWarpData {
        val warp = warpHttpService.get(id)
        checkNotNull(warp) { "Warp not found" }

        val updatedWarp =
            warpHttpService.update(
                id = id,
                name = newName,
                world = warp.world,
                x = warp.x,
                y = warp.y,
                z = warp.z,
                pitch = warp.pitch.toFloat(),
                yaw = warp.yaw.toFloat(),
            )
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

    fun setNames(names: List<MinecraftWarpNameIndex200ResponseInner>) {
        cachedNames = names.toMutableList()
    }
}

private fun namedResourceFromWarp(warp: MinecraftWarpData) = MinecraftWarpNameIndex200ResponseInner(id = warp.id, name = warp.name)
