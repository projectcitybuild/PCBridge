package com.projectcitybuild.pcbridge.features.spawns.hooks.listeners

import com.projectcitybuild.pcbridge.features.spawns.domain.repositories.SpawnRepository
import com.projectcitybuild.pcbridge.features.spawns.spawnsTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.tracedSync
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerRespawnEvent

class PlayerRespawnListener(
    private val spawnRepository: SpawnRepository,
) : Listener {
    // Do not suspend. The server reads the respawn location when this function
    // returns, thus a location that is set later has no effect.
    @EventHandler(ignoreCancelled = true)
    fun onPlayerRespawn(event: PlayerRespawnEvent) = event.tracedSync(spawnsTracer, this::class.java) {
        if (event.isBedSpawn || event.isAnchorSpawn) return@tracedSync

        val world = event.respawnLocation.world
        val spawn = spawnRepository.getSync(world)
        event.respawnLocation = spawn
    }
}
