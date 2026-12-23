package com.projectcitybuild.pcbridge.persistence.sqlite

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.BanSyncStatus
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBanAlreadyExists
import java.net.InetAddress
import java.sql.Connection
import java.sql.ResultSet
import java.time.Instant
import java.util.UUID

/**
 * Saves a ban and its outbox event in one transaction.
 *
 * Open the database with [SqliteDatabaseSchema] before you use this store.
 */
class SqliteLocalBanStore(
    private val database: SqlitePersistenceStore,
) : LocalBanStore {
    private val events = OutboxEventTable(database)

    private val connection: Connection
        get() = database.connection

    override suspend fun createBanAndOutboxEvent(
        ban: LocalBan,
        eventFactory: (LocalBan) -> OutboxEvent,
    ): LocalBan = withDatabase {
        database.transaction {
            val activeBan = connection
                .prepareStatement(
                    """
                    SELECT 1 FROM local_bans
                    WHERE player_uuid = ? AND unbanned_at IS NULL
                        AND (expires_at IS NULL OR expires_at > ?)
                    LIMIT 1
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, ban.playerUuid.toString())
                    statement.setLong(2, ban.createdAt.toEpochMilli())
                    statement.executeQuery().use { it.next() }
                }
            if (activeBan) throw LocalBanAlreadyExists()
            val storedBan = ban.copy(stateVersion = nextStateVersion(ban.playerUuid, ban.createdAt))
            val event = eventFactory(storedBan)
            require(event.id == storedBan.eventId) { "Ban and outbox event IDs must match" }
            require(event.eventType == BAN_EVENT_TYPE) { "Ban outbox event has an unexpected event type" }
            require(events.find(event.id) == null) { "Ban event ${event.id} already exists" }
            connection
                .prepareStatement(
                    """
                    INSERT INTO local_bans (
                        event_id, player_uuid, player_alias, banner_uuid, banner_alias,
                        reason, additional_info, created_at, expires_at, ip_address,
                        state_version, unbanned_at, sync_status
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, storedBan.eventId.toString())
                    statement.setString(2, storedBan.playerUuid.toString())
                    statement.setString(3, storedBan.playerAlias)
                    statement.setString(4, storedBan.bannerUuid?.toString())
                    statement.setString(5, storedBan.bannerAlias)
                    statement.setString(6, storedBan.reason)
                    statement.setString(7, storedBan.additionalInfo)
                    statement.setLong(8, storedBan.createdAt.toEpochMilli())
                    statement.setNullableLong(9, storedBan.expiresAt?.toEpochMilli())
                    statement.setString(10, storedBan.ipAddress)
                    statement.setLong(11, storedBan.stateVersion)
                    statement.setNullableLong(12, storedBan.unbannedAt?.toEpochMilli())
                    statement.setString(13, storedBan.syncStatus.name)
                    statement.executeUpdate()
                }
            events.insert(event)
            storedBan
        }
    }

    override suspend fun unbanAndCreateOutboxEvent(
        eventId: UUID,
        playerUuid: UUID,
        playerAlias: String,
        unbannedAt: Instant,
        eventFactory: (LocalBan) -> OutboxEvent,
    ): LocalBan? = withDatabase {
        database.transaction {
            val activeBan = queryActiveBan(
                predicate = "player_uuid = ?",
                value = playerUuid.toString(),
                now = unbannedAt,
            )
            val hasLocalHistory = connection
                .prepareStatement("SELECT 1 FROM local_bans WHERE player_uuid = ? LIMIT 1")
                .use { statement ->
                    statement.setString(1, playerUuid.toString())
                    statement.executeQuery().use { it.next() }
                }
            if (activeBan == null && hasLocalHistory) return@transaction null
            val updatedBan = if (activeBan == null) {
                LocalBan(
                    eventId = eventId,
                    playerUuid = playerUuid,
                    playerAlias = playerAlias,
                    bannerUuid = null,
                    bannerAlias = null,
                    reason = "",
                    additionalInfo = null,
                    createdAt = unbannedAt,
                    stateVersion = nextStateVersion(playerUuid, unbannedAt),
                    unbannedAt = unbannedAt,
                )
            } else {
                activeBan.copy(
                    stateVersion = nextStateVersion(playerUuid, unbannedAt),
                    unbannedAt = unbannedAt,
                    syncStatus = BanSyncStatus.PENDING_SYNC,
                )
            }
            val event = eventFactory(updatedBan)
            require(event.id == eventId) { "Unban and outbox event IDs must match" }
            if (activeBan != null) {
                require(event.id != activeBan.eventId) { "Unban and ban event IDs must differ" }
            }
            require(event.eventType == BAN_UNBAN_EVENT_TYPE) { "Unban outbox event has an unexpected event type" }
            require(events.find(event.id) == null) { "Unban event ${event.id} already exists" }
            if (activeBan == null) {
                connection
                    .prepareStatement(
                        """
                        INSERT INTO local_bans (
                            event_id, player_uuid, player_alias, banner_uuid, banner_alias,
                            reason, additional_info, created_at, expires_at, ip_address,
                            state_version, unbanned_at, sync_status
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                    ).use { statement ->
                        statement.setString(1, updatedBan.eventId.toString())
                        statement.setString(2, updatedBan.playerUuid.toString())
                        statement.setString(3, updatedBan.playerAlias)
                        statement.setString(4, null)
                        statement.setString(5, null)
                        statement.setString(6, updatedBan.reason)
                        statement.setString(7, null)
                        statement.setLong(8, updatedBan.createdAt.toEpochMilli())
                        statement.setNullableLong(9, null)
                        statement.setString(10, null)
                        statement.setLong(11, updatedBan.stateVersion)
                        statement.setLong(12, updatedBan.unbannedAt!!.toEpochMilli())
                        statement.setString(13, updatedBan.syncStatus.name)
                        statement.executeUpdate()
                    }
            } else {
                connection
                    .prepareStatement(
                        """
                        UPDATE local_bans
                        SET state_version = ?, unbanned_at = ?, sync_status = ?, last_error = NULL
                        WHERE event_id = ? AND unbanned_at IS NULL
                        """.trimIndent(),
                    ).use { statement ->
                        statement.setLong(1, updatedBan.stateVersion)
                        statement.setLong(2, unbannedAt.toEpochMilli())
                        statement.setString(3, BanSyncStatus.PENDING_SYNC.name)
                        statement.setString(4, activeBan.eventId.toString())
                        check(statement.executeUpdate() == 1) { "Local ban changed while it was being unbanned" }
                    }
            }
            events.insert(event)
            updatedBan
        }
    }

    override suspend fun findActiveByUuid(
        playerUuid: UUID,
        now: Instant,
    ): LocalBan? = withDatabase {
        queryActiveBan("player_uuid = ?", playerUuid.toString(), now)
    }

    override suspend fun findActiveByIp(
        ipAddress: InetAddress,
        now: Instant,
    ): LocalBan? = withDatabase {
        queryActiveBan("ip_address = ?", ipAddress.hostAddress.lowercase(), now)
    }

    override suspend fun listPendingSync(limit: Int): List<LocalBan> = withDatabase {
        require(limit > 0) { "limit must be positive" }
        connection
            .prepareStatement(
                "SELECT * FROM local_bans WHERE sync_status IN (?, ?) ORDER BY created_at LIMIT ?",
            ).use { statement ->
                statement.setString(1, BanSyncStatus.PENDING_SYNC.name)
                statement.setString(2, BanSyncStatus.SYNC_FAILED.name)
                statement.setInt(3, limit)
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) add(result.toLocalBan())
                    }
                }
            }
    }

    override suspend fun markSyncFailed(
        eventId: UUID,
        error: String,
    ) = withDatabase {
        val state = eventState(eventId)
        if (state == null) {
            connection
                .prepareStatement(
                    "UPDATE local_bans SET sync_status = ?, last_error = ? WHERE event_id = ?",
                ).use { statement ->
                    statement.setString(1, BanSyncStatus.SYNC_FAILED.name)
                    statement.setString(2, error.take(MAX_ERROR_LENGTH))
                    statement.setString(3, eventId.toString())
                    statement.executeUpdate()
                }
        } else {
            val (playerUuid, stateVersion) = state
            connection
                .prepareStatement(
                    """
                    UPDATE local_bans SET sync_status = ?, last_error = ?
                    WHERE player_uuid = ? AND state_version = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, BanSyncStatus.SYNC_FAILED.name)
                    statement.setString(2, error.take(MAX_ERROR_LENGTH))
                    statement.setString(3, playerUuid)
                    statement.setLong(4, stateVersion)
                    statement.executeUpdate()
                }
        }
        Unit
    }

    override suspend fun removeAfterRemoteConfirmation(eventId: UUID) = withDatabase {
        val state = eventState(eventId)
        if (state == null) {
            connection
                .prepareStatement(
                    "UPDATE local_bans SET sync_status = ?, last_error = NULL WHERE event_id = ?",
                ).use { statement ->
                    statement.setString(1, BanSyncStatus.SYNCED.name)
                    statement.setString(2, eventId.toString())
                    statement.executeUpdate()
                }
        } else {
            connection
                .prepareStatement(
                    """
                UPDATE local_bans SET sync_status = ?, last_error = NULL
                WHERE player_uuid = ? AND state_version = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, BanSyncStatus.SYNCED.name)
                    statement.setString(2, state.first)
                    statement.setLong(3, state.second)
                    statement.executeUpdate()
                }
        }
        Unit
    }

    override suspend fun reconcileStaleState(
        eventId: UUID,
        stateVersion: Long,
        isBanned: Boolean,
        reconciledAt: Instant,
    ) = withDatabase {
        database.transaction {
            val state = eventState(eventId) ?: return@transaction
            if (state.second != stateVersion) return@transaction

            connection
                .prepareStatement(
                    """
                UPDATE local_bans
                SET unbanned_at = ?, sync_status = ?, last_error = NULL
                WHERE player_uuid = ? AND state_version = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setNullableLong(1, if (isBanned) null else reconciledAt.toEpochMilli())
                    statement.setString(2, BanSyncStatus.SYNCED.name)
                    statement.setString(3, state.first)
                    statement.setLong(4, stateVersion)
                    statement.executeUpdate()
                }
            Unit
        }
    }

    private suspend fun <T> withDatabase(block: () -> T): T = database.withPersistence(block)

    private fun nextStateVersion(
        playerUuid: UUID,
        occurredAt: Instant,
    ): Long {
        // Client versions are even; web-originated versions use the odd value at the same timestamp.
        val epochMicroseconds = (occurredAt.epochSecond * 1_000_000) + (occurredAt.nano / 1_000)
        val timestampVersion = epochMicroseconds * 2
        val nextLocalVersion = connection
            .prepareStatement(
                "SELECT COALESCE(MAX(state_version), 0) FROM local_bans WHERE player_uuid = ?",
            ).use { statement ->
                statement.setString(1, playerUuid.toString())
                statement.executeQuery().use { result ->
                    check(result.next())
                    val currentVersion = result.getLong(1)
                    currentVersion + if (currentVersion % 2L == 0L) 2L else 1L
                }
            }

        return maxOf(timestampVersion, nextLocalVersion)
    }

    private fun eventState(eventId: UUID): Pair<String, Long>? {
        val event = events.find(eventId) ?: return null
        val payload = runCatching {
            JsonParser
                .parseString(event.payload)
                .asJsonObject
                .getAsJsonObject("payload")
        }.getOrNull() ?: return null
        val uuid = payload
            .get("banned_uuid")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString ?: return null
        val version = payload
            .get("state_version")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asLong ?: 0L
        return uuid to version
    }

    private fun queryActiveBan(
        predicate: String,
        value: String,
        now: Instant,
    ): LocalBan? = connection
        .prepareStatement(
            """
            SELECT * FROM local_bans
            WHERE $predicate AND unbanned_at IS NULL AND (expires_at IS NULL OR expires_at > ?)
            ORDER BY created_at DESC LIMIT 1
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, value)
            statement.setLong(2, now.toEpochMilli())
            statement.executeQuery().use { result ->
                if (result.next()) result.toLocalBan() else null
            }
        }

    private fun ResultSet.toLocalBan() = LocalBan(
        eventId = UUID.fromString(getString("event_id")),
        playerUuid = UUID.fromString(getString("player_uuid")),
        playerAlias = getString("player_alias"),
        bannerUuid = getString("banner_uuid")?.let(UUID::fromString),
        bannerAlias = getString("banner_alias"),
        reason = getString("reason"),
        additionalInfo = getString("additional_info"),
        createdAt = Instant.ofEpochMilli(getLong("created_at")),
        expiresAt = getNullableLong("expires_at")?.let(Instant::ofEpochMilli),
        ipAddress = getString("ip_address"),
        stateVersion = getLong("state_version"),
        unbannedAt = getNullableLong("unbanned_at")?.let(Instant::ofEpochMilli),
        syncStatus = BanSyncStatus.valueOf(getString("sync_status")),
    )

    private companion object {
        const val BAN_EVENT_TYPE = "ban.create"
        const val BAN_UNBAN_EVENT_TYPE = "ban.unban"
    }
}
