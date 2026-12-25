package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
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
                        player = data.player.toDomain(),
                        roles = data.roles.map { it.toDomain() },
                        badges = data.allBadges(),
                        opElevation = data.elevation?.toDomain(),
                        purchasedPermissions = data.permissionNodes.map { it.toDomain() },
                        // An older version of PCB does not send these.
                        cosmetics = data.cosmetics.orEmpty().map { it.toDomain() },
                        loadout = data.loadout?.toDomain(),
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
        val player: PlayerProfile? = null,
        val roles: List<PlayerRole> = emptyList(),
        val badges: List<PlayerBadge> = emptyList(),
        val opElevation: OpElevation? = null,
        val purchasedPermissions: List<PurchasedPermission> = emptyList(),
        val cosmetics: List<OwnedCosmetic> = emptyList(),
        val loadout: Loadout? = null,
    ) : PlayerSyncedState() {
        // Show only the ID, because a log must not contain personal data.
        override fun toString() = "Valid(playerId=${player?.id})"
    }
}
