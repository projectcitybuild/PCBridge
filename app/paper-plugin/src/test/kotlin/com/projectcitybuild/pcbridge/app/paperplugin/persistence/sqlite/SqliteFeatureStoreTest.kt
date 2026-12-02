package com.projectcitybuild.pcbridge.app.paperplugin.persistence.sqlite

import com.projectcitybuild.pcbridge.app.paperplugin.assembly.SqliteOutboxStore
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Instant
import java.util.UUID

class SqliteFeatureStoreTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `outbox event survives reopening and expired lease can be reclaimed`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val event = event(now)

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            store.enqueue(event)
            assertNotNull(store.claim(event.id, now, now.plusSeconds(5)))
        }

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val recoveredAt = now.plusSeconds(6)
            assertNotNull(store.findById(event.id))
            store.recoverExpiredLeases(recoveredAt)
            assertEquals(OutboxStatus.PENDING, store.findById(event.id)?.status)
            assertNotNull(store.claim(event.id, recoveredAt, recoveredAt.plusSeconds(30)))
            assertNull(store.claim(event.id, recoveredAt, recoveredAt.plusSeconds(30)))
        }
    }

    @Test
    fun `version one database resets unfenced leases during migration`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val event = event(now)

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            database.connection.createStatement().use { statement ->
                statement.execute("CREATE TABLE schema_version (version INTEGER NOT NULL)")
                statement.execute("INSERT INTO schema_version(version) VALUES (1)")
                statement.execute(
                    """
                    CREATE TABLE outbox_events (
                        id TEXT PRIMARY KEY NOT NULL,
                        event_type TEXT NOT NULL,
                        payload TEXT NOT NULL,
                        payload_version INTEGER NOT NULL,
                        created_at INTEGER NOT NULL,
                        attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
                        next_attempt_at INTEGER NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('PENDING','IN_FLIGHT','DELIVERED','FAILED')),
                        lease_until INTEGER,
                        last_error TEXT,
                        delivered_at INTEGER
                    )
                    """.trimIndent(),
                )
                statement.execute(
                    """
                    CREATE TABLE local_bans (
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
                statement.execute(
                    """
                    INSERT INTO outbox_events (
                        id, event_type, payload, payload_version, created_at, attempts,
                        next_attempt_at, status, lease_until, last_error, delivered_at
                    ) VALUES (
                        '${event.id}', '${event.eventType}', '${event.payload}', ${event.payloadVersion},
                        ${now.toEpochMilli()}, 0, ${now.toEpochMilli()}, 'IN_FLIGHT',
                        ${now.plusSeconds(30).toEpochMilli()}, NULL, NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val migrated = store.findById(event.id)!!

            assertEquals(OutboxStatus.PENDING, migrated.status)
            assertNull(migrated.leaseUntil)
            assertNull(migrated.leaseToken)
        }
    }

    @Test
    fun `failed outbox event remains inspectable and can be replayed`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val event = event(now)
            store.enqueue(event)
            val leaseToken = store.claim(event.id, now, now.plusSeconds(30))!!
            store.markFailed(event.id, leaseToken, "Permanent rejection")

            assertEquals(OutboxStatus.FAILED, store.findById(event.id)?.status)
            assertTrue(store.replayFailed(event.id, now.plusSeconds(1)))
            assertEquals(
                OutboxStatus.PENDING,
                store.findDueEvents(10, now.plusSeconds(1)).single().status,
            )
            assertFalse(store.replayFailed(event.id, now.plusSeconds(1)))
        }
    }

    @Test
    fun `concurrent claims grant exactly one delivery lease`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val event = event(now)
            store.enqueue(event)

            val claims = coroutineScope {
                (1..16)
                    .map {
                        async(Dispatchers.IO) {
                            store.claim(event.id, now, now.plusSeconds(30))
                        }
                    }.awaitAll()
            }

            assertEquals(1, claims.count { it != null })
        }
    }

    @Test
    fun `stale lease token cannot transition a reclaimed event`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val event = event(now)
            store.enqueue(event)
            val staleToken = store.claim(event.id, now, now.plusSeconds(5))!!
            store.recoverExpiredLeases(now.plusSeconds(6))
            val currentToken = store.claim(event.id, now.plusSeconds(6), now.plusSeconds(30))!!

            assertFalse(staleToken == currentToken)
            val staleDelivery = runCatching {
                store.markDelivered(event.id, staleToken, now.plusSeconds(7))
            }
            val staleRetry = runCatching {
                store.scheduleRetry(
                    event.id,
                    staleToken,
                    attempts = 1,
                    nextAttemptAt = now.plusSeconds(10),
                    error = "stale retry",
                )
            }
            assertTrue(staleDelivery.isFailure)
            assertTrue(staleRetry.isFailure)
            store.markDelivered(event.id, currentToken, now.plusSeconds(7))

            assertEquals(OutboxStatus.DELIVERED, store.findById(event.id)?.status)
        }
    }

    @Test
    fun `ban and outbox event are committed as one operation`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val event = event(Instant.parse("2026-01-01T00:00:00Z"))
            store.enqueue(event)
            val ban = LocalBan(
                eventId = event.id,
                playerUuid = UUID.randomUUID(),
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Test",
                additionalInfo = null,
                createdAt = event.createdAt,
            )

            val failure = runCatching { store.createBanAndOutboxEvent(ban, event) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
            assertNull(store.findActiveByUuid(ban.playerUuid, event.createdAt))
        }
    }

    @Test
    fun `expired local ban is not active`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val event = event(now)
            val ban = LocalBan(
                eventId = event.id,
                playerUuid = UUID.randomUUID(),
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Temporary",
                additionalInfo = null,
                createdAt = now,
                expiresAt = now.plusSeconds(10),
            )
            store.createBanAndOutboxEvent(ban, event)

            assertNotNull(store.findActiveByUuid(ban.playerUuid, now))
            assertNull(store.findActiveByUuid(ban.playerUuid, now.plusSeconds(10)))
        }
    }

    private fun event(createdAt: Instant): OutboxEvent {
        val id = UUID.randomUUID()
        return OutboxEvent(
            id = id,
            eventType = "ban.create",
            payload = """{"event_id":"$id"}""",
            payloadVersion = 1,
            createdAt = createdAt,
        )
    }
}
