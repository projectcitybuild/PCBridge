package com.projectcitybuild.pcbridge.persistence.sqlite

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.outbox.contracts.PersistenceFailure
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxMetrics
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.BanSyncStatus
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBanAlreadyExists
import java.net.InetAddress
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Types
import java.time.Instant
import java.util.UUID

class SqliteOutboxStore(
    private val database: SqlitePersistenceStore,
) : OutboxStore,
    LocalBanStore {
    private val connection: Connection
        get() = database.connection

    /**
     * Opens the database and migrates its schema. Call this one time, before
     * you use other functions.
     *
     * Do not call this while a different engine uses the database.
     */
    suspend fun open() {
        database.open()
        withDatabase { migrate() }
    }

    override suspend fun enqueue(event: OutboxEvent) = withDatabase {
        database.transaction {
            val existing = findEvent(event.id)
            if (existing != null) {
                require(
                    existing.eventType == event.eventType &&
                        existing.payload == event.payload &&
                        existing.payloadVersion == event.payloadVersion &&
                        existing.coalescingKey == event.coalescingKey,
                ) {
                    "Outbox event ${event.id} was already stored with different content"
                }
                return@transaction
            }
            if (event.coalescingKey != null && replacePendingEvent(event)) {
                return@transaction
            }
            insertEvent(event)
        }
    }

    override suspend fun findDueEvents(
        limit: Int,
        now: Instant,
    ): List<OutboxEvent> = withDatabase {
        require(limit > 0) { "limit must be positive" }
        connection
            .prepareStatement(
                """
                SELECT * FROM outbox_events
                WHERE status = ? AND next_attempt_at <= ?
                ORDER BY next_attempt_at, created_at
                LIMIT ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, OutboxStatus.PENDING.name)
                statement.setLong(2, now.toEpochMilli())
                statement.setInt(3, limit)
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) add(result.toOutboxEvent())
                    }
                }
            }
    }

    override suspend fun claim(
        eventId: UUID,
        now: Instant,
        leaseUntil: Instant,
    ): UUID? = withDatabase {
        val leaseToken = UUID.randomUUID()
        val claimed = connection
            .prepareStatement(
                """
                UPDATE outbox_events
                SET status = ?, lease_until = ?, lease_token = ?
                WHERE id = ? AND status = ? AND next_attempt_at <= ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, OutboxStatus.IN_FLIGHT.name)
                statement.setLong(2, leaseUntil.toEpochMilli())
                statement.setString(3, leaseToken.toString())
                statement.setString(4, eventId.toString())
                statement.setString(5, OutboxStatus.PENDING.name)
                statement.setLong(6, now.toEpochMilli())
                statement.executeUpdate() == 1
            }
        leaseToken.takeIf { claimed }
    }

    override suspend fun markDelivered(
        eventId: UUID,
        leaseToken: UUID,
        deliveredAt: Instant,
    ) = withDatabase {
        updateClaimed(
            """
            UPDATE outbox_events
            SET status = ?, delivered_at = ?, lease_until = NULL, lease_token = NULL, last_error = NULL
            WHERE id = ? AND status = ? AND lease_token = ?
            """.trimIndent(),
        ) { statement ->
            statement.setString(1, OutboxStatus.DELIVERED.name)
            statement.setLong(2, deliveredAt.toEpochMilli())
            statement.setString(3, eventId.toString())
            statement.setString(4, OutboxStatus.IN_FLIGHT.name)
            statement.setString(5, leaseToken.toString())
        }
    }

    override suspend fun scheduleRetry(
        eventId: UUID,
        leaseToken: UUID,
        attempts: Int,
        nextAttemptAt: Instant,
        error: String,
    ) = withDatabase {
        updateClaimed(
            """
            UPDATE outbox_events
            SET status = ?, attempts = ?, next_attempt_at = ?, lease_until = NULL, lease_token = NULL, last_error = ?
            WHERE id = ? AND status = ? AND lease_token = ?
            """.trimIndent(),
        ) { statement ->
            statement.setString(1, OutboxStatus.PENDING.name)
            statement.setInt(2, attempts)
            statement.setLong(3, nextAttemptAt.toEpochMilli())
            statement.setString(4, error.take(MAX_ERROR_LENGTH))
            statement.setString(5, eventId.toString())
            statement.setString(6, OutboxStatus.IN_FLIGHT.name)
            statement.setString(7, leaseToken.toString())
        }
    }

    override suspend fun markFailed(
        eventId: UUID,
        leaseToken: UUID,
        error: String,
    ) = withDatabase {
        connection
            .prepareStatement(
                """
                UPDATE outbox_events
                SET status = ?, attempts = attempts + 1, lease_until = NULL, lease_token = NULL, last_error = ?
                WHERE id = ? AND status = ? AND lease_token = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, OutboxStatus.FAILED.name)
                statement.setString(2, error.take(MAX_ERROR_LENGTH))
                statement.setString(3, eventId.toString())
                statement.setString(4, OutboxStatus.IN_FLIGHT.name)
                statement.setString(5, leaseToken.toString())
                check(statement.executeUpdate() == 1) { "Outbox event $eventId is not in flight" }
            }
    }

    override suspend fun recoverExpiredLeases(now: Instant) = withDatabase {
        connection
            .prepareStatement(
                """
                UPDATE outbox_events
                SET status = ?, lease_until = NULL, lease_token = NULL, next_attempt_at = ?
                WHERE status = ? AND lease_until <= ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, OutboxStatus.PENDING.name)
                statement.setLong(2, now.toEpochMilli())
                statement.setString(3, OutboxStatus.IN_FLIGHT.name)
                statement.setLong(4, now.toEpochMilli())
                statement.executeUpdate()
            }
        Unit
    }

    override suspend fun replayFailed(
        eventId: UUID,
        now: Instant,
    ): Boolean = withDatabase {
        connection
            .prepareStatement(
                """
                UPDATE outbox_events
                SET status = ?, next_attempt_at = ?, lease_until = NULL, lease_token = NULL, last_error = NULL
                WHERE id = ? AND status = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, OutboxStatus.PENDING.name)
                statement.setLong(2, now.toEpochMilli())
                statement.setString(3, eventId.toString())
                statement.setString(4, OutboxStatus.FAILED.name)
                statement.executeUpdate() == 1
            }
    }

    override suspend fun listFailed(limit: Int): List<OutboxEvent> = withDatabase {
        require(limit > 0) { "limit must be positive" }

        connection
            .prepareStatement(
                "SELECT * FROM outbox_events WHERE status = ? ORDER BY created_at, id LIMIT ?",
            ).use { statement ->
                statement.setString(1, OutboxStatus.FAILED.name)
                statement.setInt(2, limit)
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) add(result.toOutboxEvent())
                    }
                }
            }
    }

    override suspend fun deleteFailed(eventId: UUID): Boolean = withDatabase {
        connection
            .prepareStatement("DELETE FROM outbox_events WHERE id = ? AND status = ?")
            .use { statement ->
                statement.setString(1, eventId.toString())
                statement.setString(2, OutboxStatus.FAILED.name)
                statement.executeUpdate() == 1
            }
    }

    override suspend fun findById(eventId: UUID): OutboxEvent? = withDatabase {
        findEvent(eventId)
    }

    override suspend fun getMetrics(): OutboxMetrics = withDatabase {
        connection
            .prepareStatement(
                """
                SELECT
                    SUM(CASE WHEN status IN (?, ?) THEN 1 ELSE 0 END) AS pending_count,
                    MIN(CASE WHEN status IN (?, ?) THEN created_at END) AS oldest_pending_at,
                    SUM(CASE WHEN status IN (?, ?) THEN attempts ELSE 0 END) AS retry_count,
                    SUM(CASE WHEN status = ? THEN 1 ELSE 0 END) AS failed_count,
                    MAX(delivered_at) AS last_delivered_at
                FROM outbox_events
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, OutboxStatus.PENDING.name)
                statement.setString(2, OutboxStatus.IN_FLIGHT.name)
                statement.setString(3, OutboxStatus.PENDING.name)
                statement.setString(4, OutboxStatus.IN_FLIGHT.name)
                statement.setString(5, OutboxStatus.PENDING.name)
                statement.setString(6, OutboxStatus.IN_FLIGHT.name)
                statement.setString(7, OutboxStatus.FAILED.name)
                statement.executeQuery().use { result ->
                    check(result.next())
                    val oldestPendingAt = result
                        .getLong("oldest_pending_at")
                        .takeUnless { result.wasNull() }
                        ?.let(Instant::ofEpochMilli)
                    val lastDeliveredAt = result
                        .getLong("last_delivered_at")
                        .takeUnless { result.wasNull() }
                        ?.let(Instant::ofEpochMilli)
                    OutboxMetrics(
                        pendingCount = result.getLong("pending_count"),
                        oldestPendingAt = oldestPendingAt,
                        retryCount = result.getLong("retry_count"),
                        permanentlyFailedCount = result.getLong("failed_count"),
                        lastSuccessfulDeliveryAt = lastDeliveredAt,
                    )
                }
            }
    }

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
            require(findEvent(event.id) == null) { "Ban event ${event.id} already exists" }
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
            insertEvent(event)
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
            require(findEvent(event.id) == null) { "Unban event ${event.id} already exists" }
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
            insertEvent(event)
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

    private suspend fun <T> withDatabase(block: () -> T): T = database.withConnection {
        try {
            block()
        } catch (failure: SQLException) {
            throw PersistenceFailure("SQLite persistence operation failed", failure)
        }
    }

    private fun insertEvent(event: OutboxEvent) {
        connection
            .prepareStatement(
                """
                INSERT INTO outbox_events (
                    id, event_type, payload, payload_version, created_at, attempts,
                    next_attempt_at, status, lease_until, lease_token, last_error, delivered_at, coalescing_key
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, event.id.toString())
                statement.setString(2, event.eventType)
                statement.setString(3, event.payload)
                statement.setInt(4, event.payloadVersion)
                statement.setLong(5, event.createdAt.toEpochMilli())
                statement.setInt(6, event.attempts)
                statement.setLong(7, event.nextAttemptAt.toEpochMilli())
                statement.setString(8, event.status.name)
                statement.setNullableLong(9, event.leaseUntil?.toEpochMilli())
                statement.setString(10, event.leaseToken?.toString())
                statement.setString(11, event.lastError)
                statement.setNullableLong(12, event.deliveredAt?.toEpochMilli())
                statement.setString(13, event.coalescingKey)
                statement.executeUpdate()
            }
    }

    private fun replacePendingEvent(event: OutboxEvent): Boolean {
        val replaced = connection
            .prepareStatement(
                "DELETE FROM outbox_events WHERE coalescing_key = ? AND status = ?",
            ).use { statement ->
                statement.setString(1, event.coalescingKey)
                statement.setString(2, OutboxStatus.PENDING.name)
                statement.executeUpdate()
            }
        if (replaced == 0) return false

        insertEvent(event)
        return true
    }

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
        val event = findEvent(eventId) ?: return null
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

    private fun findEvent(eventId: UUID): OutboxEvent? =
        connection.prepareStatement("SELECT * FROM outbox_events WHERE id = ?").use { statement ->
            statement.setString(1, eventId.toString())
            statement.executeQuery().use { result ->
                if (result.next()) result.toOutboxEvent() else null
            }
        }

    private fun updateClaimed(
        sql: String,
        bind: (PreparedStatement) -> Unit,
    ) {
        connection.prepareStatement(sql).use { statement ->
            bind(statement)
            check(statement.executeUpdate() == 1) { "Outbox event transition failed" }
        }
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

    private fun ResultSet.toOutboxEvent() = OutboxEvent(
        id = UUID.fromString(getString("id")),
        eventType = getString("event_type"),
        payload = getString("payload"),
        payloadVersion = getInt("payload_version"),
        createdAt = Instant.ofEpochMilli(getLong("created_at")),
        coalescingKey = getString("coalescing_key"),
        attempts = getInt("attempts"),
        nextAttemptAt = Instant.ofEpochMilli(getLong("next_attempt_at")),
        status = OutboxStatus.valueOf(getString("status")),
        leaseUntil = getNullableLong("lease_until")?.let(Instant::ofEpochMilli),
        leaseToken = getString("lease_token")?.let(UUID::fromString),
        lastError = getString("last_error"),
        deliveredAt = getNullableLong("delivered_at")?.let(Instant::ofEpochMilli),
    )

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

    private fun ResultSet.getNullableLong(column: String): Long? = getLong(column).let { if (wasNull()) null else it }

    private fun PreparedStatement.setNullableLong(
        index: Int,
        value: Long?,
    ) {
        if (value == null) setNull(index, Types.BIGINT) else setLong(index, value)
    }

    private fun migrate() {
        connection.createStatement().use { statement ->
            statement.execute(
                """
                CREATE TABLE IF NOT EXISTS schema_version (
                    version INTEGER NOT NULL,
                    min_compatible_version INTEGER
                )
                """.trimIndent(),
            )
            if (!hasColumn("schema_version", "min_compatible_version")) {
                statement.execute("ALTER TABLE schema_version ADD COLUMN min_compatible_version INTEGER")
            }
        }
        val (version, minCompatibleVersion) = connection.createStatement().use { statement ->
            statement.executeQuery("SELECT version, min_compatible_version FROM schema_version LIMIT 1").use { result ->
                if (result.next()) {
                    val version = result.getInt("version")
                    version to (result.getNullableLong("min_compatible_version")?.toInt() ?: version)
                } else {
                    0 to 0
                }
            }
        }
        // A newer engine can migrate the database and then fail to start. The
        // loader then starts this engine again with the newer schema.
        check(version <= SCHEMA_VERSION || minCompatibleVersion <= SCHEMA_VERSION) {
            "Database schema version $version is newer than supported"
        }
        if (version >= SCHEMA_VERSION) return

        database.transaction {
            connection.createStatement().use { statement ->
                statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS outbox_events (
                        id TEXT PRIMARY KEY NOT NULL,
                        event_type TEXT NOT NULL,
                        payload TEXT NOT NULL,
                        payload_version INTEGER NOT NULL,
                        created_at INTEGER NOT NULL,
                        attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
                        next_attempt_at INTEGER NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('PENDING','IN_FLIGHT','DELIVERED','FAILED')),
                        lease_until INTEGER,
                        lease_token TEXT,
                        last_error TEXT,
                        delivered_at INTEGER,
                        coalescing_key TEXT
                    )
                    """.trimIndent(),
                )
                if (version == 1) {
                    statement.execute("ALTER TABLE outbox_events ADD COLUMN lease_token TEXT")
                    statement.execute(
                        """
                        UPDATE outbox_events
                        SET status = 'PENDING', lease_until = NULL, next_attempt_at = 0
                        WHERE status = 'IN_FLIGHT'
                        """.trimIndent(),
                    )
                }
                if (version in 1 until SCHEMA_VERSION && !hasColumn("outbox_events", "coalescing_key")) {
                    statement.execute("ALTER TABLE outbox_events ADD COLUMN coalescing_key TEXT")
                }
                statement.execute(
                    "CREATE INDEX IF NOT EXISTS idx_outbox_due ON outbox_events(status, next_attempt_at)",
                )
                statement.execute(
                    "CREATE INDEX IF NOT EXISTS idx_outbox_lease ON outbox_events(status, lease_until)",
                )
                statement.execute(
                    "CREATE INDEX IF NOT EXISTS idx_outbox_type ON outbox_events(event_type)",
                )
                statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS local_bans (
                        event_id TEXT PRIMARY KEY NOT NULL,
                        player_uuid TEXT NOT NULL,
                        player_alias TEXT NOT NULL,
                        banner_uuid TEXT,
                        banner_alias TEXT,
                        reason TEXT NOT NULL,
                        additional_info TEXT,
                        created_at INTEGER NOT NULL,
                        expires_at INTEGER,
                        ip_address TEXT,
                        state_version INTEGER NOT NULL DEFAULT 0,
                        unbanned_at INTEGER,
                        sync_status TEXT NOT NULL CHECK (
                            sync_status IN ('PENDING_SYNC','SYNCED','SYNC_FAILED')
                        ),
                        last_error TEXT,
                        UNIQUE(player_uuid, event_id)
                    )
                    """.trimIndent(),
                )
                if (version in 1 until SCHEMA_VERSION) {
                    if (!hasColumn("local_bans", "state_version")) {
                        statement.execute("ALTER TABLE local_bans ADD COLUMN state_version INTEGER NOT NULL DEFAULT 0")
                    }
                    if (!hasColumn("local_bans", "unbanned_at")) {
                        statement.execute("ALTER TABLE local_bans ADD COLUMN unbanned_at INTEGER")
                    }
                }
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_player ON local_bans(player_uuid)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_expiry ON local_bans(expires_at)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_sync ON local_bans(sync_status)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_ip ON local_bans(ip_address)")
                statement.execute("DELETE FROM schema_version")
                statement.execute(
                    """
                    INSERT INTO schema_version(version, min_compatible_version)
                    VALUES ($SCHEMA_VERSION, $MIN_COMPATIBLE_SCHEMA_VERSION)
                    """.trimIndent(),
                )
            }
        }
    }

    private companion object {
        const val SCHEMA_VERSION = 4

        /**
         * The oldest schema version whose engines can use this schema.
         *
         * Do not change this value for a change that older engines can ignore,
         * for example a new column that permits null. Set it to
         * [SCHEMA_VERSION] for other changes. A hot reload cannot go back to an
         * older engine after such a change.
         */
        const val MIN_COMPATIBLE_SCHEMA_VERSION = 4
        const val MAX_ERROR_LENGTH = 2_000
        const val BAN_EVENT_TYPE = "ban.create"
        const val BAN_UNBAN_EVENT_TYPE = "ban.unban"
    }

    private fun hasColumn(
        table: String,
        column: String,
    ): Boolean = connection.createStatement().use { statement ->
        statement.executeQuery("PRAGMA table_info($table)").use { result ->
            while (result.next()) {
                if (result.getString("name") == column) return@use true
            }
            false
        }
    }
}
