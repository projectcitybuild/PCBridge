package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequestTeleportsInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequestTeleportsInnerFrom
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequestTeleportsInnerTo
import com.projectcitybuild.pcbridge.platform.paper.teleportation.TeleportRecorder
import org.bukkit.Location
import org.bukkit.entity.Player
import java.time.Clock
import java.util.UUID

/**
 * Puts each teleport in the outbox, which sends it to PCB. A teleport that
 * occurs while PCB is not available is sent later.
 */
class TeleportHistoryOutbox(
    private val outbox: ReliableEventOutbox,
    private val clock: Clock = Clock.systemUTC(),
) : TeleportRecorder {
    override suspend fun record(
        player: Player,
        from: Location,
        to: Location,
    ) {
        val now = clock.instant()
        val teleport = MinecraftPlayerTeleportIngestStoreRequestTeleportsInner(
            id = UUID.randomUUID(),
            playerUuid = player.uniqueId.toString(),
            from = MinecraftPlayerTeleportIngestStoreRequestTeleportsInnerFrom(
                worldUuid = from.world.uid,
                worldName = from.world.name,
                x = from.x,
                y = from.y,
                z = from.z,
                pitch = from.pitch.toDouble(),
                yaw = from.yaw.toDouble(),
            ),
            to = MinecraftPlayerTeleportIngestStoreRequestTeleportsInnerTo(
                worldUuid = to.world.uid,
                worldName = to.world.name,
                x = to.x,
                y = to.y,
                z = to.z,
                pitch = to.pitch.toDouble(),
                yaw = to.yaw.toDouble(),
            ),
            teleportedAt = now.toString(),
        )
        outbox.enqueue(
            OutboxEvent(
                id = teleport.id,
                eventType = EVENT_TYPE,
                payload = Gson().toJson(teleport),
                payloadVersion = 1,
                createdAt = now,
            ),
        )
    }

    companion object {
        const val EVENT_TYPE = "player.teleport"
    }
}
