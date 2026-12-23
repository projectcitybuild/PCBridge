package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import java.sql.Connection

/**
 * The tables of the database, and the migrations that make them.
 */
class SqliteDatabaseSchema(
    private val database: SqlitePersistenceStore,
) {
    private val connection: Connection
        get() = database.connection

    /**
     * Opens the database and migrates its schema. Call this one time, before
     * you use the stores.
     *
     * Do not call this while a different engine uses the database.
     */
    suspend fun open() {
        database.open()
        database.withPersistence { migrate() }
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
    }
}
