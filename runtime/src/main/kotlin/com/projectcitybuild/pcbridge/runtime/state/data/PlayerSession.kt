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
import java.util.UUID

data class PlayerSession(
    val synced: PlayerSyncedState,
    val connectedAt: LocalDateTime,
    val afkStartedAt: Instant? = null,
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
                        blockedUuids = data.social.blockedUuids
                            .mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
                            .toSet(),
                        incomingFriendRequests = data.social.incomingFriendRequests,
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
        /**
         * Players in a block relationship with this player, in either direction.
         * Chat, join/leave messages, teleport requests and private messages are
         * hidden between them. See [com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks]
         */
        val blockedUuids: Set<UUID> = emptySet(),
        val incomingFriendRequests: Int = 0,
    ) : PlayerSyncedState()
}
