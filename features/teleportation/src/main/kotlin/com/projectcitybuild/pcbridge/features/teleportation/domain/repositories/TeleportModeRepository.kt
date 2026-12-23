package com.projectcitybuild.pcbridge.features.teleportation.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import com.projectcitybuild.pcbridge.runtime.state.data.toApi
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import java.util.UUID

/**
 * PCB stores the teleport mode of each player. The session has a copy, which
 * comes from the response that authorizes the connection.
 */
class TeleportModeRepository(
    private val playerHttpService: PlayerHttpService,
    private val session: SessionStore,
) {
    /**
     * Gets [TeleportMode.REQUEST] if there is no data for the player, because
     * a player must not get a visitor without their consent.
     */
    fun get(playerUUID: UUID): TeleportMode = session.state.players[playerUUID]
        ?.syncedValue
        ?.player
        ?.teleportMode
        ?: TeleportMode.REQUEST

    /**
     * Saves [mode] in PCB, and then in the session. If PCB does not accept the
     * change, this throws and the session does not change.
     *
     * @return false if the player does not have data in the session. Then there
     * is no change, because the new mode would have no effect.
     */
    suspend fun set(
        playerUUID: UUID,
        mode: TeleportMode,
    ): Boolean {
        if (session.state.players[playerUUID]?.syncedValue?.player == null) return false

        playerHttpService.setTeleportMode(playerUUID, mode.toApi())

        session.mutate { state ->
            // Copy the current session, thus a change since the read is kept.
            val playerSession = state.players[playerUUID] ?: return@mutate state
            val synced = playerSession.syncedValue ?: return@mutate state
            val profile = synced.player ?: return@mutate state
            val updated = playerSession.copy(
                synced = synced.copy(player = profile.copy(teleportMode = mode)),
            )
            state.copy(players = state.players + (playerUUID to updated))
        }
        return true
    }
}
