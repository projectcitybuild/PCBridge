package com.projectcitybuild.pcbridge.features.spawns.domain.repositories

import com.projectcitybuild.pcbridge.core.filestorage.FileStorage
import com.projectcitybuild.pcbridge.features.spawns.domain.data.SerializableSpawn
import com.projectcitybuild.pcbridge.features.spawns.spawnsTracer
import kotlinx.coroutines.coroutineScope
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SpawnRepository(
    private val server: Server,
    private val fileStorage: FileStorage<SerializableSpawn>,
) {
    private val cache = ConcurrentHashMap<UUID, CachedSpawn>()

    suspend fun get(world: World): Location = spawnsTracer.trace("SpawnRepository.get") {
        val cached = cache[world.uid]
            ?: CachedSpawn(fileStorage.read(world.spawnMetaFile())?.toLocation(world)).let { loaded ->
                // Keep a spawn that was set during the read
                cache.putIfAbsent(world.uid, loaded) ?: loaded
            }
        cached.locationOrDefault(world)
    }

    /**
     * Gets the spawn without suspension, for an event that needs its result
     * immediately. This reads a file if the spawn of [world] is not loaded.
     */
    fun getSync(world: World): Location = cache
        .computeIfAbsent(world.uid) {
            CachedSpawn(fileStorage.readSync(world.spawnMetaFile())?.toLocation(world))
        }.locationOrDefault(world)

    suspend fun set(location: Location) = spawnsTracer.trace("SpawnRepository.set") {
        val world = location.world

        world.spawnLocation = location

        // Minecraft API does not save yaw and pitch, so we unfortunately need to
        // handle this ourselves. We'll store the data in a folder nested inside the
        // world's folder to keep it synced (i.e. make clean up unnecessary)
        fileStorage.write(
            file = world.spawnMetaFile(),
            data = SerializableSpawn.fromLocation(location),
        )
        cache[world.uid] = CachedSpawn(location)
    }

    suspend fun allLoaded(): List<Location> = spawnsTracer.trace("SpawnRepository.all") {
        // TODO: is this concurrent?
        return@trace coroutineScope {
            server.worlds.map { get(it) }
        }
    }
}

/** @property location null if the world does not have a saved spawn. */
private data class CachedSpawn(
    val location: Location?,
) {
    // The world spawn does not have yaw and pitch
    fun locationOrDefault(world: World): Location = location?.clone() ?: world.spawnLocation
}

private fun World.spawnMetaFile(): File {
    return File(worldFolder, "meta/spawn.json")
}
