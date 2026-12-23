package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxMetrics
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import java.sql.Connection
import java.sql.PreparedStatement
import java.time.Instant
import java.util.UUID

/**
 * Open the database with [SqliteDatabaseSchema] before you use this store.
 */
class SqliteOutboxStore(
    private val database: SqlitePersistenceStore,
) : OutboxStore {
    private val events = OutboxEventTable(database)

    private val connection: Connection
        get() = database.connection

    override suspend fun enqueue(event: OutboxEvent) = withDatabase {
        database.transaction {
            val existing = events.find(event.id)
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
            events.insert(event)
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

    override suspend fun deleteDelivered(
        eventId: UUID,
        leaseToken: UUID,
    ) = withDatabase {
        updateClaimed(
            "DELETE FROM outbox_events WHERE id = ? AND status = ? AND lease_token = ?",
        ) { statement ->
            statement.setString(1, eventId.toString())
            statement.setString(2, OutboxStatus.IN_FLIGHT.name)
            statement.setString(3, leaseToken.toString())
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
        events.find(eventId)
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

    private suspend fun <T> withDatabase(block: () -> T): T = database.withPersistence(block)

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

        events.insert(event)
        return true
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
}
