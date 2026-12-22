package com.projectcitybuild.pcbridge.features.homes.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.HomesMinecraftPlayerHomeLimit200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.HomeHttpService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.UUID

class HomeRepository(
    private val homeHttpService: HomeHttpService,
) {
    // TODO: store this elsewhere so we can evict data on player quit
    private val namesPerPlayer = mutableMapOf<UUID, List<MinecraftPlayerHomeNameIndex200ResponseInner>>()

    suspend fun names(playerUUID: UUID): List<MinecraftPlayerHomeNameIndex200ResponseInner> {
        val cached = namesPerPlayer[playerUUID]
        if (cached != null) {
            return cached
        }
        val names = homeHttpService.names(playerUUID)
        namesPerPlayer[playerUUID] = names
        return names
    }

    suspend fun all(
        playerUUID: UUID,
        page: Int = 1,
        size: Int,
    ): PaginatedList<MinecraftHomeData> {
        return homeHttpService.all(
            playerUUID = playerUUID,
            page = page,
            size = size,
        )
    }

    suspend fun get(
        playerUUID: UUID,
        name: String,
    ): MinecraftHomeData? = withContext(Dispatchers.IO) {
        val nameList = names(playerUUID)
        val match = nameList.firstOrNull { it.name.equals(name, ignoreCase = true) }
        checkNotNull(match) { "Home ($name) not found" }

        homeHttpService.get(playerUUID, match.id)
    }

    suspend fun create(
        name: String,
        location: Location,
        player: Player,
    ): MinecraftHomeData {
        val home =
            homeHttpService.create(
                playerUUID = player.uniqueId,
                name = name,
                world = location.world.name,
                x = location.x,
                y = location.y,
                z = location.z,
                pitch = location.pitch,
                yaw = location.yaw,
            )
        namesPerPlayer[player.uniqueId] =
            names(player.uniqueId)
                .toMutableList()
                .also {
                    val namedResource = namedResourceFromHome(home)
                    // In case names() fetched from remote and already has the fresh data
                    if (!it.contains(namedResource)) {
                        it.add(namedResource)
                    }
                }
        return home
    }

    suspend fun move(
        name: String,
        location: Location,
        player: Player,
    ): MinecraftHomeData {
        val nameList = names(player.uniqueId)
        val home = nameList.firstOrNull { it.name == name }
        checkNotNull(home) { "Home ($name) not found" }

        return homeHttpService.update(
            id = home.id,
            playerUUID = player.uniqueId,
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
        player: Player,
    ): MinecraftHomeData {
        val home = homeHttpService.get(player.uniqueId, id)
        checkNotNull(home) { "Home not found" }

        val updatedHome =
            homeHttpService.update(
                id = id,
                playerUUID = player.uniqueId,
                name = newName,
                world = home.world,
                x = home.x,
                y = home.y,
                z = home.z,
                pitch = home.pitch.toFloat(),
                yaw = home.yaw.toFloat(),
            )
        namesPerPlayer[player.uniqueId] =
            names(player.uniqueId).map {
                if (it.id == updatedHome.id) {
                    namedResourceFromHome(updatedHome)
                } else {
                    it
                }
            }
        return updatedHome
    }

    suspend fun delete(
        player: Player,
        name: String,
    ) {
        val nameList = names(player.uniqueId)
        val match = nameList.firstOrNull { it.name == name }
        checkNotNull(match) { "Home ($name) not found" }

        homeHttpService.delete(
            playerUUID = player.uniqueId,
            id = match.id,
        )
        namesPerPlayer[player.uniqueId] =
            nameList
                .filter { it.id != match.id }
    }

    suspend fun limit(player: Player): HomesMinecraftPlayerHomeLimit200Response {
        return homeHttpService.limit(player.uniqueId)
    }
}

private fun namedResourceFromHome(home: MinecraftHomeData) = MinecraftPlayerHomeNameIndex200ResponseInner(id = home.id, name = home.name)
