package com.projectcitybuild.pcbridge.features.bans.domain.data

import java.time.Instant
import java.util.UUID

data class LocalBan(
    val eventId: UUID,
    val playerUuid: UUID,
    val playerAlias: String,
    val bannerUuid: UUID?,
    val bannerAlias: String?,
    val reason: String,
    val additionalInfo: String?,
    val createdAt: Instant,
    val expiresAt: Instant? = null,
    val ipAddress: String? = null,
    val stateVersion: Long = 0,
    val unbannedAt: Instant? = null,
    val syncStatus: BanSyncStatus = BanSyncStatus.PENDING_SYNC,
)
