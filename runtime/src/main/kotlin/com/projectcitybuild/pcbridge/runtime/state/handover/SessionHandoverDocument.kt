package com.projectcitybuild.pcbridge.runtime.state.handover

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Account
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Badge
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Player
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Role
import com.projectcitybuild.pcbridge.runtime.state.data.OpElevation
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The session state that an engine gives to the next engine in a swap.
 *
 * Increment [CURRENT_VERSION] when you make a change that an older engine
 * cannot read. An engine that cannot read the document authorizes the online
 * players again.
 */
@Serializable
internal data class SessionHandoverDocument(
    val version: Int,
    val players: List<PlayerSessionRecord>,
) {
    companion object {
        const val CURRENT_VERSION = 1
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
    val account: Account? = null,
    val player: Player? = null,
    val roles: List<Role> = emptyList(),
    val badges: List<Badge> = emptyList(),
    val opElevation: OpElevationRecord? = null,
) {
    fun toState() = PlayerSyncedState.Valid(
        account = account,
        player = player,
        roles = roles,
        badges = badges,
        opElevation = opElevation?.toDomain(),
    )

    companion object {
        fun from(state: PlayerSyncedState.Valid) = SyncedRecord(
            account = state.account,
            player = state.player,
            roles = state.roles,
            badges = state.badges,
            opElevation = state.opElevation?.let(OpElevationRecord::from),
        )
    }
}

@Serializable
internal data class OpElevationRecord(
    val id: Long,
    val playerId: Long,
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
