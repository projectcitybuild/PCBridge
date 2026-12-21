package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Account
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Badge
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Player
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Role
import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/**
 * @param entityId The entity ID of the player who joined with this session, or
 * null if the player did not join yet. Each connection of a player has a
 * different entity, thus this value tells which connection owns the session.
 */
data class PlayerSession(
    val synced: PlayerSyncedState,
    val connectedAt: LocalDateTime,
    val afkStartedAt: Instant? = null,
    val entityId: Int? = null,
) {
    val syncedValue: PlayerSyncedState.Valid?
        get() = synced as? PlayerSyncedState.Valid

    val afk: Boolean
        get() = afkStartedAt != null

    fun sessionSeconds(time: LocalizedTime): Long {
        val now = time.now()
        val diff = Duration.between(connectedAt, now)
        return diff.toSeconds()
    }

    companion object {
        fun fromPlayerData(
            data: PlayerData?,
            connectedAt: LocalDateTime,
        ) = PlayerSession(
            connectedAt = connectedAt,
            synced =
                if (data == null) {
                    PlayerSyncedState.Unavailable
                } else {
                    PlayerSyncedState.Valid(
                        account = data.account,
                        player = data.player,
                        roles = data.roles,
                        badges = data.badges,
                        opElevation = data.elevation?.toDomain(),
                    )
                },
        )
    }
}

sealed class PlayerSyncedState {
    object Unavailable : PlayerSyncedState()

    data class Valid(
        val account: Account? = null,
        val player: Player? = null,
        val roles: List<Role> = emptyList(),
        val badges: List<Badge> = emptyList(),
        val opElevation: OpElevation? = null,
    ) : PlayerSyncedState()
}
