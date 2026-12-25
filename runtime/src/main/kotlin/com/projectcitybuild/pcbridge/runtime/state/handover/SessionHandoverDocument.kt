package com.projectcitybuild.pcbridge.runtime.state.handover

import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.OpElevation
import com.projectcitybuild.pcbridge.runtime.state.data.OwnedCosmetic
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerBadge
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerProfile
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerRole
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The session state that an engine gives to the next engine in a swap.
 *
 * Increment [CURRENT_VERSION] when you make a change that an older engine
 * cannot read. An engine that cannot read the document authorizes the online
 * players again. To prevent this, also add an upgrade from the version before,
 * as in [upgradeFromVersion3].
 */
@Serializable
internal data class SessionHandoverDocument(
    val version: Int,
    val players: List<PlayerSessionRecord>,
) {
    companion object {
        const val CURRENT_VERSION = 4
    }
}

@Serializable
internal data class PlayerSessionRecord(
    val uuid: String,
    val connectedAt: String,
    val afkStartedAt: String? = null,
    val synced: SyncedRecord? = null,
    val entityId: Int? = null,
) {
    fun toSession(): Pair<UUID, PlayerSession> = UUID.fromString(uuid) to PlayerSession(
        connectedAt = LocalDateTime.parse(connectedAt),
        afkStartedAt = afkStartedAt?.let(Instant::parse),
        synced = synced?.toState() ?: PlayerSyncedState.Unavailable,
        // The player entity does not change in a swap.
        entityId = entityId,
    )

    companion object {
        fun from(
            uuid: UUID,
            session: PlayerSession,
        ) = PlayerSessionRecord(
            uuid = uuid.toString(),
            connectedAt = session.connectedAt.toString(),
            afkStartedAt = session.afkStartedAt?.toString(),
            synced = session.syncedValue?.let(SyncedRecord::from),
            entityId = session.entityId,
        )
    }
}

@Serializable
internal data class SyncedRecord(
    val player: ProfileRecord? = null,
    val roles: List<RoleRecord> = emptyList(),
    val badges: List<BadgeRecord> = emptyList(),
    val opElevation: OpElevationRecord? = null,
    val purchasedPermissions: List<ExpiringRecord> = emptyList(),
    val cosmetics: List<ExpiringRecord> = emptyList(),
    val loadout: LoadoutRecord? = null,
) {
    fun toState() = PlayerSyncedState.Valid(
        player = player?.toDomain(),
        roles = roles.map { it.toDomain() },
        badges = badges.map { it.toDomain() },
        opElevation = opElevation?.toDomain(),
        purchasedPermissions = purchasedPermissions.map { PurchasedPermission(it.id, it.expiry) },
        cosmetics = cosmetics.map { OwnedCosmetic(it.id, it.expiry) },
        loadout = loadout?.toDomain(),
    )

    companion object {
        fun from(state: PlayerSyncedState.Valid) = SyncedRecord(
            player = state.player?.let(ProfileRecord::from),
            roles = state.roles.map(RoleRecord::from),
            badges = state.badges.map(BadgeRecord::from),
            opElevation = state.opElevation?.let(OpElevationRecord::from),
            purchasedPermissions = state.purchasedPermissions.map { ExpiringRecord(it.node, it.expiresAt?.toString()) },
            cosmetics = state.cosmetics.map { ExpiringRecord(it.id, it.expiresAt?.toString()) },
            loadout = state.loadout?.let(LoadoutRecord::from),
        )
    }
}

@Serializable
internal data class ProfileRecord(
    val id: Int,
    val lastSeenAt: String? = null,
    // Not optional: a missing value must not hide a flagged player.
    val connectionFlagged: Boolean,
    val teleportMode: TeleportMode,
    val nickname: String? = null,
    val muted: Boolean = false,
) {
    fun toDomain() = PlayerProfile(
        id = id,
        lastSeenAt = lastSeenAt,
        connectionFlagged = connectionFlagged,
        teleportMode = teleportMode,
        nickname = nickname,
        muted = muted,
    )

    companion object {
        fun from(profile: PlayerProfile) = ProfileRecord(
            id = profile.id,
            lastSeenAt = profile.lastSeenAt,
            connectionFlagged = profile.connectionFlagged,
            teleportMode = profile.teleportMode,
            nickname = profile.nickname,
            muted = profile.muted,
        )
    }
}

@Serializable
internal data class RoleRecord(
    val id: Int,
    val name: String,
    val minecraftName: String? = null,
    val minecraftHoverText: String? = null,
    val minecraftDisplayName: String? = null,
    val roleType: String? = null,
    val displayPriority: Int? = null,
) {
    fun toDomain() = PlayerRole(
        id = id,
        name = name,
        minecraftName = minecraftName,
        minecraftHoverText = minecraftHoverText,
        minecraftDisplayName = minecraftDisplayName,
        roleType = roleType,
        displayPriority = displayPriority,
    )

    companion object {
        fun from(role: PlayerRole) = RoleRecord(
            id = role.id,
            name = role.name,
            minecraftName = role.minecraftName,
            minecraftHoverText = role.minecraftHoverText,
            minecraftDisplayName = role.minecraftDisplayName,
            roleType = role.roleType,
            displayPriority = role.displayPriority,
        )
    }
}

@Serializable
internal data class BadgeRecord(
    val displayName: String,
    val unicodeIcon: String,
) {
    fun toDomain() = PlayerBadge(
        displayName = displayName,
        unicodeIcon = unicodeIcon,
    )

    companion object {
        fun from(badge: PlayerBadge) = BadgeRecord(
            displayName = badge.displayName,
            unicodeIcon = badge.unicodeIcon,
        )
    }
}

@Serializable
internal data class OpElevationRecord(
    val id: Int,
    val playerId: Int,
    val reason: String,
    val startedAt: String,
    val endsAt: String,
) {
    fun toDomain() = OpElevation(
        id = id,
        playerId = playerId,
        reason = reason,
        startedAt = Instant.parse(startedAt),
        endsAt = Instant.parse(endsAt),
    )

    companion object {
        fun from(elevation: OpElevation) = OpElevationRecord(
            id = elevation.id,
            playerId = elevation.playerId,
            reason = elevation.reason,
            startedAt = elevation.startedAt.toString(),
            endsAt = elevation.endsAt.toString(),
        )
    }
}

/**
 * Something that the player owns until a specified time.
 */
@Serializable
internal data class ExpiringRecord(
    val id: String,
    val expiresAt: String? = null,
) {
    val expiry: Instant?
        get() = expiresAt?.let(Instant::parse)
}

@Serializable
internal data class LoadoutRecord(
    val cosmeticIds: List<String>,
    val changedAt: String,
) {
    fun toDomain() = Loadout(
        cosmeticIds = cosmeticIds,
        changedAt = Instant.parse(changedAt),
    )

    companion object {
        fun from(loadout: Loadout) = LoadoutRecord(
            cosmeticIds = loadout.cosmeticIds,
            changedAt = loadout.changedAt.toString(),
        )
    }
}
