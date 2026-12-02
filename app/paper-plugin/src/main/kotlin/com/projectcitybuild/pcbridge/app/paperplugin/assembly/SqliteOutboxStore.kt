package com.projectcitybuild.pcbridge.app.paperplugin.assembly

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.outbox.contracts.PersistenceFailure
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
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
    private val connection: Connection = database.connection

    init {
        migrate()
    }

    override suspend fun enqueue(event: OutboxEvent) = withDatabase {
        database.transaction {
            val existing = findEvent(event.id)
            if (existing != null) {
                require(
                    existing.eventType == event.eventType &&
                        existing.payload == event.payload &&
                        existing.payloadVersion == event.payloadVersion,
                ) {
                    "Outbox event ${event.id} was already stored with different content"
                }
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

    override suspend fun findById(eventId: UUID): OutboxEvent? = withDatabase {
        findEvent(eventId)
    }

    override suspend fun createBanAndOutboxEvent(
        ban: LocalBan,
        event: OutboxEvent,
    ) = withDatabase {
        require(event.id == ban.eventId) { "Ban and outbox event IDs must match" }
        require(event.eventType == BAN_EVENT_TYPE) { "Ban outbox event has an unexpected event type" }
        database.transaction {
            require(findEvent(event.id) == null) { "Ban event ${event.id} already exists" }
            val activeBan = connection
                .prepareStatement(
                    """
                    SELECT 1 FROM local_bans
                    WHERE player_uuid = ? AND sync_status != ?
                        AND (expires_at IS NULL OR expires_at > ?)
                    LIMIT 1
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, ban.playerUuid.toString())
                    statement.setString(2, BanSyncStatus.SYNCED.name)
                    statement.setLong(3, ban.createdAt.toEpochMilli())
                    statement.executeQuery().use { it.next() }
                }
            if (activeBan) throw LocalBanAlreadyExists()
            connection
                .prepareStatement(
                    """
                    INSERT INTO local_bans (
                        event_id, player_uuid, player_alias, banner_uuid, banner_alias,
                        reason, additional_info, created_at, expires_at, ip_address, sync_status
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, ban.eventId.toString())
                    statement.setString(2, ban.playerUuid.toString())
                    statement.setString(3, ban.playerAlias)
                    statement.setString(4, ban.bannerUuid?.toString())
                    statement.setString(5, ban.bannerAlias)
                    statement.setString(6, ban.reason)
                    statement.setString(7, ban.additionalInfo)
                    statement.setLong(8, ban.createdAt.toEpochMilli())
                    statement.setNullableLong(9, ban.expiresAt?.toEpochMilli())
                    statement.setString(10, ban.ipAddress)
                    statement.setString(11, ban.syncStatus.name)
                    statement.executeUpdate()
                }
            insertEvent(event)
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
        connection
            .prepareStatement(
                "UPDATE local_bans SET sync_status = ?, last_error = ? WHERE event_id = ?",
            ).use { statement ->
                statement.setString(1, BanSyncStatus.SYNC_FAILED.name)
                statement.setString(2, error.take(MAX_ERROR_LENGTH))
                statement.setString(3, eventId.toString())
                statement.executeUpdate()
            }
        Unit
    }

    override suspend fun removeAfterRemoteConfirmation(eventId: UUID) = withDatabase {
        connection.prepareStatement("DELETE FROM local_bans WHERE event_id = ?").use { statement ->
            statement.setString(1, eventId.toString())
            statement.executeUpdate()
        }
        Unit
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
                    next_attempt_at, status, lease_until, lease_token, last_error, delivered_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                statement.executeUpdate()
            }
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
            WHERE $predicate AND sync_status != ? AND (expires_at IS NULL OR expires_at > ?)
            ORDER BY created_at DESC LIMIT 1
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, value)
            statement.setString(2, BanSyncStatus.SYNCED.name)
            statement.setLong(3, now.toEpochMilli())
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
                    version INTEGER NOT NULL
                )
                """.trimIndent(),
            )
        }
        val version = connection.createStatement().use { statement ->
            statement.executeQuery("SELECT version FROM schema_version LIMIT 1").use { result ->
                if (result.next()) result.getInt(1) else 0
            }
        }
        check(version <= SCHEMA_VERSION) { "Database schema version $version is newer than supported" }
        if (version == SCHEMA_VERSION) return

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
                        delivered_at INTEGER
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
                        sync_status TEXT NOT NULL CHECK (
                            sync_status IN ('PENDING_SYNC','SYNCED','SYNC_FAILED')
                        ),
                        last_error TEXT,
                        UNIQUE(player_uuid, event_id)
                    )
                    """.trimIndent(),
                )
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_player ON local_bans(player_uuid)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_expiry ON local_bans(expires_at)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_sync ON local_bans(sync_status)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_local_bans_ip ON local_bans(ip_address)")
                statement.execute("DELETE FROM schema_version")
                statement.execute("INSERT INTO schema_version(version) VALUES ($SCHEMA_VERSION)")
            }
        }
    }

    private companion object {
        const val SCHEMA_VERSION = 2
        const val MAX_ERROR_LENGTH = 2_000
        const val BAN_EVENT_TYPE = "ban.create"
    }
}
