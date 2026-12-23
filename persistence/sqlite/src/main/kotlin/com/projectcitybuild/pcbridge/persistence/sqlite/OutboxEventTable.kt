package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import java.sql.Connection
import java.sql.ResultSet
import java.time.Instant
import java.util.UUID

/**
 * The queries of the `outbox_events` table that more than one store uses.
 *
 * These functions do not lock the database or start a transaction. Call them in
 * the transaction of the store, thus the event and the other changes are saved
 * together.
 */
internal class OutboxEventTable(
    private val database: SqlitePersistenceStore,
) {
    private val connection: Connection
        get() = database.connection

    fun insert(event: OutboxEvent) {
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

    fun find(eventId: UUID): OutboxEvent? = connection
        .prepareStatement("SELECT * FROM outbox_events WHERE id = ?")
        .use { statement ->
            statement.setString(1, eventId.toString())
            statement.executeQuery().use { result ->
                if (result.next()) result.toOutboxEvent() else null
            }
        }
}

internal fun ResultSet.toOutboxEvent() = OutboxEvent(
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
