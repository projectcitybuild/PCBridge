package com.projectcitybuild.pcbridge.features.sync.hooks.events

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.core.support.java.uuidFromUnsanitizedString
import com.projectcitybuild.pcbridge.features.sync.domain.actions.SyncPlayer
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler

/**
 * Gets the data of an online player again. This also kicks the player if PCB
 * banned them.
 */
class PlayerChangedHandler(
    private val syncPlayer: SyncPlayer,
) : ServerEventHandler {
    override val type = ServerEventType.player_changed

    override suspend fun handle(event: MinecraftServerEventData) {
        val playerUUID = uuidFromUnsanitizedString(requireNotNull(event.key) { "The event has no player" })

        syncPlayer.execute(playerUUID)
    }
}
