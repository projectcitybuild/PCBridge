package com.projectcitybuild.pcbridge.features.gameplay.domain.services

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.features.gameplay.domain.data.SpeedType
import org.bukkit.entity.Player

class PlayerSpeedService(
    private val playerHttpService: PlayerHttpService,
) {
    /**
     * Saves the speed first, thus the player keeps their current speed if PCB
     * does not save the new one.
     */
    suspend fun set(
        player: Player,
        type: SpeedType,
        speed: Double,
    ) {
        when (type) {
            SpeedType.FLY -> playerHttpService.setFlySpeed(player.uniqueId, speed)
            SpeedType.WALK -> playerHttpService.setWalkSpeed(player.uniqueId, speed)
        }
        apply(player, type, speed)
    }

    /**
     * Gives the player the speeds that PCB has for them.
     */
    suspend fun restore(player: Player) {
        val saved = playerHttpService.get(player.uniqueId) ?: return
        if (!player.isOnline) return

        apply(player, SpeedType.FLY, saved.flySpeed)
        apply(player, SpeedType.WALK, saved.walkSpeed)
    }

    private fun apply(
        player: Player,
        type: SpeedType,
        speed: Double,
    ) {
        when (type) {
            SpeedType.FLY -> player.flySpeed = type.toBukkit(speed)
            SpeedType.WALK -> player.walkSpeed = type.toBukkit(speed)
        }
    }
}
