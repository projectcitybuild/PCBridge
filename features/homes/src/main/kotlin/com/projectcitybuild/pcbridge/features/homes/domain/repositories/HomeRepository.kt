package com.projectcitybuild.pcbridge.features.homes.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.HomeHttpService
import com.projectcitybuild.pcbridge.features.homes.domain.data.Home
import com.projectcitybuild.pcbridge.features.homes.domain.data.HomeLimit
import com.projectcitybuild.pcbridge.features.homes.domain.data.HomeName
import com.projectcitybuild.pcbridge.features.homes.domain.data.toDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.UUID

class HomeRepository(
    private val homeHttpService: HomeHttpService,
) {
    // TODO: store this elsewhere so we can evict data on player quit
    private val namesPerPlayer = mutableMapOf<UUID, List<HomeName>>()

    suspend fun names(playerUUID: UUID): List<HomeName> {
        val cached = namesPerPlayer[playerUUID]
        if (cached != null) {
            return cached
        }
        val names = homeHttpService.names(playerUUID).map { it.toDomain() }
        namesPerPlayer[playerUUID] = names
        return names
    }

    suspend fun all(
        playerUUID: UUID,
        page: Int = 1,
        size: Int,
    ): PaginatedList<Home> {
        return homeHttpService.all(
            playerUUID = playerUUID,
            page = page,
            size = size,
        ).map { it.toDomain() }
    }

    suspend fun get(
        playerUUID: UUID,
        name: String,
    ): Home? = withContext(Dispatchers.IO) {
        val nameList = names(playerUUID)
        val match = nameList.firstOrNull { it.name.equals(name, ignoreCase = true) }
        checkNotNull(match) { "Home ($name) not found" }

        homeHttpService.get(playerUUID, match.id)?.toDomain()
    }

    suspend fun create(
        name: String,
        location: Location,
        player: Player,
    ): Home {
        val home =
            homeHttpService.create(
                playerUUID = player.uniqueId,
                name = name,
                worldUuid = location.world.uid,
                x = location.x,
                y = location.y,
                z = location.z,
                pitch = location.pitch,
                yaw = location.yaw,
            ).toDomain()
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
    ): Home {
        val nameList = names(player.uniqueId)
        val home = nameList.firstOrNull { it.name == name }
        checkNotNull(home) { "Home ($name) not found" }

        return homeHttpService.update(
            id = home.id,
            playerUUID = player.uniqueId,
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
        player: Player,
    ): Home {
        val home = homeHttpService.get(player.uniqueId, id)?.toDomain()
        checkNotNull(home) { "Home not found" }

        val updatedHome =
            homeHttpService.update(
                id = id,
                playerUUID = player.uniqueId,
                name = newName,
                worldUuid = home.worldUuid,
                x = home.x,
                y = home.y,
                z = home.z,
                pitch = home.pitch,
                yaw = home.yaw,
            ).toDomain()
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

    suspend fun limit(player: Player): HomeLimit {
        return homeHttpService.limit(player.uniqueId).toDomain()
    }
}

private fun namedResourceFromHome(home: Home) = HomeName(id = home.id, name = home.name)
