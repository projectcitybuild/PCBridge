@file:UseSerializers(
    AccountSerializer::class,
    BadgeSerializer::class,
    PlayerSerializer::class,
    RoleSerializer::class,
)

package com.projectcitybuild.pcbridge.runtime.state.handover

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.Account
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
import com.projectcitybuild.pcbridge.runtime.state.data.OpElevation
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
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
        const val CURRENT_VERSION = 2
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
    val player: MinecraftPlayer? = null,
    val roles: List<MinecraftConnectionRoleData> = emptyList(),
    val badges: List<MinecraftConnectionBadgeData> = emptyList(),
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

/**
 * Writes an OpenAPI model as a JSON string. The generated models support Gson
 * only, thus kotlinx-serialization cannot write them.
 */
internal abstract class OpenApiModelSerializer<T : Any>(
    private val type: Class<T>,
) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(type.name, PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: T,
    ) = encoder.encodeString(GSON.toJson(value))

    override fun deserialize(decoder: Decoder): T = GSON.fromJson(decoder.decodeString(), type)

    private companion object {
        val GSON = Gson()
    }
}

internal object AccountSerializer : OpenApiModelSerializer<Account>(Account::class.java)

internal object PlayerSerializer : OpenApiModelSerializer<MinecraftPlayer>(MinecraftPlayer::class.java)

internal object RoleSerializer : OpenApiModelSerializer<MinecraftConnectionRoleData>(MinecraftConnectionRoleData::class.java)

internal object BadgeSerializer : OpenApiModelSerializer<MinecraftConnectionBadgeData>(MinecraftConnectionBadgeData::class.java)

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
