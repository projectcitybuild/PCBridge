package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.TeleportHttpService
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportHistoryEnd
import com.projectcitybuild.pcbridge.platform.paper.teleportation.PlayerTeleporter
import com.projectcitybuild.pcbridge.platform.paper.teleportation.exceptions.TeleportFailedException
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause
import java.util.UUID

class TeleportHistoryService(
    private val server: Server,
    private val teleportHttpService: TeleportHttpService,
    private val playerTeleporter: PlayerTeleporter,
) {
    suspend fun page(
        player: Player,
        page: Int,
        size: Int,
    ) = teleportHttpService.all(player.uniqueId, page = page, size = size)

    /**
     * Moves [player] to one of the two locations of a teleport in their history.
     *
     * PCB finds [teleportId] only in the history of [player], thus a player
     * cannot use the ID of a different player.
     */
    suspend fun jump(
        player: Player,
        teleportId: UUID,
        end: TeleportHistoryEnd,
    ) {
        val teleport = teleportHttpService.get(player.uniqueId, teleportId)
        if (teleport == null) {
            player.sendMessage(l10n.teleportation.errorTeleportHistoryEntryMissing)
            return
        }
        val saved = when (end) {
            TeleportHistoryEnd.FROM -> teleport.from
            TeleportHistoryEnd.TO -> teleport.to
        }
        val world = server.getWorld(UUID.fromString(saved.worldUuid))
        if (world == null) {
            player.sendMessage(l10n.teleportation.errorTeleportHistoryEntryWorldUnavailable(saved.worldName))
            return
        }
        try {
            playerTeleporter.move(
                player = player,
                destination = Location(world, saved.x, saved.y, saved.z, saved.yaw.toFloat(), saved.pitch.toFloat()),
                cause = TeleportCause.COMMAND,
            )
        } catch (_: TeleportFailedException) {
            player.sendMessage(l10n.teleportation.errorTeleportFailed)
            return
        }
        // A world border can change the destination
        val location = player.location
        player.sendMessage(
            l10n.teleportation.teleportedToLocation(
                world = location.world.name,
                x = location.blockX,
                y = location.blockY,
                z = location.blockZ,
            ),
        )
    }
}
