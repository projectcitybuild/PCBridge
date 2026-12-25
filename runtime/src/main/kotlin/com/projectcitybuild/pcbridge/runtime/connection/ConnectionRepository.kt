package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ConnectionHttpService
import org.bukkit.Location
import java.net.InetAddress
import java.util.UUID

class ConnectionRepository(
    private val httpService: ConnectionHttpService,
) {
    suspend fun auth(
        uuid: UUID,
        ip: InetAddress?,
    ): MinecraftConnectionAuthData = httpService.auth(
        playerUUID = uuid,
        ip = ip?.hostAddress,
    )

    /**
     * Gets the current data of a player who is online already.
     */
    suspend fun state(
        uuid: UUID,
        ip: InetAddress?,
    ): MinecraftConnectionAuthData = httpService.state(
        playerUUID = uuid,
        ip = ip?.hostAddress,
    )

    suspend fun start(uuid: UUID) = httpService.start(playerUUID = uuid)

    suspend fun reportOnline(uuids: List<UUID>) = httpService.reportOnlinePlayers(playerUUIDs = uuids)

    suspend fun end(
        uuid: UUID,
        sessionSeconds: Long,
        location: Location,
    ) = httpService.end(
        playerUUID = uuid,
        sessionSeconds = sessionSeconds,
        worldUUID = location.world?.uid
            ?: throw IllegalStateException("Player location has no world"),
        x = location.x,
        y = location.y,
        z = location.z,
        pitch = location.pitch.toDouble(),
        yaw = location.yaw.toDouble(),
    )
}
