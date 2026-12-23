package com.projectcitybuild.pcbridge.features.spawns.hooks.listeners

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.features.spawns.domain.repositories.SpawnRepository
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.world.WorldLoadEvent

/**
 * Loads the spawn of each world before a player needs it, thus a respawn does
 * not have to read a file.
 */
class SpawnPreloadListener(
    server: Server,
    private val spawnRepository: SpawnRepository,
) : Listener {
    init {
        server.worlds.forEach(::preload)
    }

    @EventHandler
    fun onWorldLoad(event: WorldLoadEvent) = preload(event.world)

    private fun preload(world: World) {
        try {
            spawnRepository.getSync(world)
        } catch (failure: Exception) {
            logSync.error(failure) { "Failed to load the spawn of world ${world.name}" }
        }
    }
}
