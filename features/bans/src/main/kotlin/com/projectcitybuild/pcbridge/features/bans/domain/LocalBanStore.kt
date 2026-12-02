package com.projectcitybuild.pcbridge.features.bans.domain

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import java.net.InetAddress
import java.time.Instant
import java.util.UUID

interface LocalBanStore {
    suspend fun createBanAndOutboxEvent(
        ban: LocalBan,
        eventFactory: (LocalBan) -> OutboxEvent,
    ): LocalBan

    suspend fun unbanAndCreateOutboxEvent(
        eventId: UUID,
        playerUuid: UUID,
        playerAlias: String,
        unbannedAt: Instant,
        eventFactory: (LocalBan) -> OutboxEvent,
    ): LocalBan?

    suspend fun findActiveByUuid(
        playerUuid: UUID,
        now: Instant,
    ): LocalBan?

    suspend fun findActiveByIp(
        ipAddress: InetAddress,
        now: Instant,
    ): LocalBan?

    suspend fun listPendingSync(limit: Int): List<LocalBan>

    suspend fun markSyncFailed(
        eventId: UUID,
        error: String,
    )

    suspend fun removeAfterRemoteConfirmation(eventId: UUID)

    suspend fun reconcileStaleState(
        eventId: UUID,
        stateVersion: Long,
        isBanned: Boolean,
        reconciledAt: Instant,
    )
}
