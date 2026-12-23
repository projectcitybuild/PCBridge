package com.projectcitybuild.pcbridge.features.nickname.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MinecraftPlayerNicknameChangeHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import java.util.UUID

/**
 * PCB stores the nickname of each player. The session has a copy, which comes
 * from the response that authorizes the connection.
 */
class NicknameRepository(
    private val playerHttpService: PlayerHttpService,
    private val nicknameChangeHttpService: MinecraftPlayerNicknameChangeHttpService,
    private val session: SessionStore,
) {
    /**
     * Gets the nickname from PCB, or null if the player does not have one.
     */
    suspend fun fetch(playerUUID: UUID): String? = playerHttpService
        .get(playerUUID)
        .nickname
        ?.takeIf { it.isNotBlank() }

    /**
     * Gets the copy in the session.
     */
    fun cached(playerUUID: UUID): String? = session.state.players[playerUUID]
        ?.syncedValue
        ?.player
        ?.nickname
        ?.takeIf { it.isNotBlank() }

    /**
     * Saves [nickname] in PCB, and then in the session. A null [nickname] removes
     * it. If PCB does not accept the change, this throws and the session does not
     * change.
     */
    suspend fun set(
        playerUUID: UUID,
        nickname: String?,
    ) {
        // This endpoint also keeps the history of nickname changes.
        nicknameChangeHttpService.record(playerUUID, nickname)

        session.mutate { state ->
            // Copy the current session, thus a change since the read is kept.
            val playerSession = state.players[playerUUID] ?: return@mutate state
            val synced = playerSession.syncedValue ?: return@mutate state
            val profile = synced.player ?: return@mutate state
            val updated = playerSession.copy(
                synced = synced.copy(player = profile.copy(nickname = nickname)),
            )
            state.copy(players = state.players + (playerUUID to updated))
        }
    }
}
