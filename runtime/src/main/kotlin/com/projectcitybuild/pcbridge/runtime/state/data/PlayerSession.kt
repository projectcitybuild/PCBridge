package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.Account
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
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

    // The synced data contains personal data, thus do not let it go to a log.
    override fun toString() = "PlayerSession(synced=$synced, connectedAt=$connectedAt, afkStartedAt=$afkStartedAt, entityId=$entityId)"

    companion object {
        fun fromPlayerData(
            data: MinecraftConnectionPlayerData?,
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
    object Unavailable : PlayerSyncedState() {
        override fun toString() = "Unavailable"
    }

    data class Valid(
        val account: Account? = null,
        val player: MinecraftPlayer? = null,
        val roles: List<MinecraftConnectionRoleData> = emptyList(),
        val badges: List<MinecraftConnectionBadgeData> = emptyList(),
        val opElevation: OpElevation? = null,
    ) : PlayerSyncedState() {
        // The account contains the email address, thus show only the IDs.
        override fun toString() = "Valid(accountId=${account?.id}, playerId=${player?.id})"
    }
}
