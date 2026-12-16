package com.projectcitybuild.pcbridge.persistence.sqlite

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxMetrics
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.UuidBanHttpService
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.BanSyncStatus
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.features.bans.domain.services.BanOutboxHandler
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
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.logging.Logger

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
            assertNull(store.claim(event.id, now.plusSeconds(4), now.plusSeconds(9)))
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
    fun `enqueue replaces a matching pending event during the debounce window`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val coalescingKey = "item.text.audit:sign:world-id:2:64:3"
        val first = event(now).copy(
            eventType = "item.text.audit",
            payload = """{"content":"First"}""",
            nextAttemptAt = now.plusSeconds(30),
            coalescingKey = coalescingKey,
        )
        val latest = event(now.plusSeconds(5)).copy(
            eventType = "item.text.audit",
            payload = """{"content":"Second"}""",
            nextAttemptAt = now.plusSeconds(35),
            coalescingKey = coalescingKey,
        )

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            store.enqueue(first)
            store.enqueue(latest)

            assertNull(store.findById(first.id))
            assertEquals(latest, store.findById(latest.id))
            assertTrue(store.findDueEvents(limit = 10, now = now.plusSeconds(34)).isEmpty())
            assertEquals(listOf(latest.id), store.findDueEvents(limit = 10, now = now.plusSeconds(35)).map { it.id })
        }
    }

    @Test
    fun `enqueue coalesces pending retries after an earlier event is claimed`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val coalescingKey = "item.text.audit:sign:world-id:2:64:3"
        val first = event(now).copy(
            eventType = "item.text.audit",
            payload = """{"content":"First"}""",
            nextAttemptAt = now.plusSeconds(30),
            coalescingKey = coalescingKey,
        )
        val second = event(now.plusSeconds(5)).copy(
            eventType = "item.text.audit",
            payload = """{"content":"Second"}""",
            nextAttemptAt = now.plusSeconds(35),
            coalescingKey = coalescingKey,
        )
        val latest = event(now.plusSeconds(10)).copy(
            eventType = "item.text.audit",
            payload = """{"content":"Latest"}""",
            nextAttemptAt = now.plusSeconds(40),
            coalescingKey = coalescingKey,
        )

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            store.enqueue(first)
            val lease = store.claim(first.id, now.plusSeconds(30), now.plusSeconds(60))!!
            store.enqueue(second)
            store.scheduleRetry(first.id, lease, 1, now.plusSeconds(70), "temporary failure")

            store.enqueue(latest)

            assertNull(store.findById(first.id))
            assertNull(store.findById(second.id))
            assertEquals(latest, store.findById(latest.id))
        }
    }

    @Test
    fun `outbox metrics report backlog retries failures and successful delivery`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val pending = event(now.minusSeconds(120))
        val delivered = event(now.minusSeconds(60))
        val failed = event(now)

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            store.enqueue(pending)
            store.enqueue(delivered)
            store.enqueue(failed)

            val pendingLease = store.claim(pending.id, now, now.plusSeconds(30))!!
            store.scheduleRetry(pending.id, pendingLease, 2, now.plusSeconds(10), "temporary outage")
            val deliveredLease = store.claim(delivered.id, now, now.plusSeconds(30))!!
            store.markDelivered(delivered.id, deliveredLease, now)
            val failedLease = store.claim(failed.id, now, now.plusSeconds(30))!!
            store.markFailed(failed.id, failedLease, "unsupported payload version")

            assertEquals(
                OutboxMetrics(
                    pendingCount = 1,
                    oldestPendingAt = pending.createdAt,
                    retryCount = 2,
                    permanentlyFailedCount = 1,
                    lastSuccessfulDeliveryAt = now,
                ),
                store.getMetrics(),
            )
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
    fun `failed outbox events can be listed and deleted only while failed`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val failed = event(now)
            val pending = event(now.plusSeconds(1))
            store.enqueue(failed)
            store.enqueue(pending)
            val leaseToken = store.claim(failed.id, now, now.plusSeconds(30))!!
            store.markFailed(failed.id, leaseToken, "Permanent rejection")

            assertEquals(listOf(failed.id), store.listFailed(10).map { it.id })
            assertFalse(store.deleteFailed(pending.id))
            assertNotNull(store.findById(pending.id))

            assertTrue(store.deleteFailed(failed.id))
            assertNull(store.findById(failed.id))
            assertFalse(store.deleteFailed(failed.id))
            assertTrue(store.listFailed(10).isEmpty())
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
            val staleFailure = runCatching {
                store.markFailed(event.id, staleToken, "stale failure")
            }
            assertTrue(staleFailure.isFailure)
            assertEquals(OutboxStatus.IN_FLIGHT, store.findById(event.id)?.status)
            assertEquals(currentToken, store.findById(event.id)?.leaseToken)
            store.markDelivered(event.id, currentToken, now.plusSeconds(7))

            assertEquals(OutboxStatus.DELIVERED, store.findById(event.id)?.status)
        }
    }

    @Test
    fun `retry delay prevents a duplicate claim until the retry is due`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val event = event(now)
            store.enqueue(event)
            val leaseToken = store.claim(event.id, now, now.plusSeconds(30))!!
            store.scheduleRetry(
                eventId = event.id,
                leaseToken = leaseToken,
                attempts = 1,
                nextAttemptAt = now.plusSeconds(60),
                error = "temporary failure",
            )

            assertNull(store.claim(event.id, now.plusSeconds(59), now.plusSeconds(89)))
            assertNotNull(store.claim(event.id, now.plusSeconds(60), now.plusSeconds(90)))
        }
    }

    @Test
    fun `local ban and its create event are committed in one transaction`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val ban = LocalBan(
                eventId = UUID.randomUUID(),
                playerUuid = UUID.randomUUID(),
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Test",
                additionalInfo = null,
                createdAt = now,
            )

            val storedBan = store.createBanAndOutboxEvent(ban) { banEvent(it) }

            assertEquals(clientVersion(now), storedBan.stateVersion)
            assertNotNull(store.findById(ban.eventId))
            assertNotNull(store.findActiveByUuid(ban.playerUuid, now))
        }
    }

    @Test
    fun `outbox insert failure rolls back the local ban write`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val ban = LocalBan(
                eventId = UUID.randomUUID(),
                playerUuid = UUID.randomUUID(),
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Test",
                additionalInfo = null,
                createdAt = now,
            )
            database.connection.createStatement().use { statement ->
                statement.execute(
                    """
                    CREATE TRIGGER reject_ban_outbox
                    BEFORE INSERT ON outbox_events
                    WHEN NEW.event_type = 'ban.create'
                    BEGIN
                        SELECT RAISE(ABORT, 'forced outbox failure');
                    END
                    """.trimIndent(),
                )
            }

            val failure = runCatching {
                store.createBanAndOutboxEvent(ban) { banEvent(it) }
            }.exceptionOrNull()

            assertNotNull(failure)
            assertNull(store.findActiveByUuid(ban.playerUuid, now))
            assertNull(store.findById(ban.eventId))
        }
    }

    @Test
    fun `local unban is durable and supersedes pending ban after restart`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val ban = LocalBan(
            eventId = UUID.randomUUID(),
            playerUuid = UUID.randomUUID(),
            playerAlias = "Player",
            bannerUuid = null,
            bannerAlias = null,
            reason = "Test",
            additionalInfo = null,
            createdAt = now,
        )
        val unbanEventId = UUID.randomUUID()

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val storedBan = store.createBanAndOutboxEvent(ban) { banEvent(it) }
            assertEquals(clientVersion(now), storedBan.stateVersion)

            val unbanned = store.unbanAndCreateOutboxEvent(
                eventId = unbanEventId,
                playerUuid = ban.playerUuid,
                playerAlias = ban.playerAlias,
                unbannedAt = now.plusSeconds(1),
            ) { updatedBan -> banEvent(updatedBan, "ban.unban", unbanEventId) }!!

            assertEquals(clientVersion(now.plusSeconds(1)), unbanned.stateVersion)
            assertEquals(now.plusSeconds(1), unbanned.unbannedAt)
            assertNull(store.findActiveByUuid(ban.playerUuid, now.plusSeconds(1)))
        }

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            assertNull(store.findActiveByUuid(ban.playerUuid, now.plusSeconds(2)))
            assertEquals(OutboxStatus.PENDING, store.findById(ban.eventId)?.status)
            assertEquals(OutboxStatus.PENDING, store.findById(unbanEventId)?.status)
            assertTrue(
                store.findById(unbanEventId)?.payload?.contains(
                    "\"state_version\":${clientVersion(now.plusSeconds(1))}",
                ) == true,
            )
        }
    }

    @Test
    fun `stale ban after web unban clears the matching local ban`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")
        val reconciliationTime = now.plusSeconds(10)

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val ban = LocalBan(
                eventId = UUID.randomUUID(),
                playerUuid = UUID.randomUUID(),
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Test",
                additionalInfo = null,
                createdAt = now,
            )
            val storedBan = store.createBanAndOutboxEvent(ban) { banEvent(it) }
            val api = mock<UuidBanHttpService>()
            whenever(api.createEvent(any())).thenReturn(
                JsonParser.parseString(
                    """{"status":"stale","state_version":${storedBan.stateVersion + 1},"is_banned":false}""",
                ),
            )
            val handler = BanOutboxHandler(
                api,
                store,
                Logger.getLogger("SqliteFeatureStoreTest"),
                Clock.fixed(reconciliationTime, ZoneOffset.UTC),
            )

            assertEquals(OutboxDelivery.Delivered, handler.deliver(store.findById(ban.eventId)!!))
            assertNull(store.findActiveByUuid(ban.playerUuid, reconciliationTime))
            val syncStatus = database.connection.prepareStatement(
                "SELECT sync_status FROM local_bans WHERE event_id = ?",
            ).use { statement ->
                statement.setString(1, ban.eventId.toString())
                statement.executeQuery().use { result ->
                    check(result.next())
                    result.getString("sync_status")
                }
            }
            assertEquals(BanSyncStatus.SYNCED.name, syncStatus)
        }
    }

    @Test
    fun `stale ban after newer local ban leaves the newer state pending and active`() = runTest {
        val now = Instant.parse("2026-01-01T00:00:00Z")

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val originalBan = LocalBan(
                eventId = UUID.randomUUID(),
                playerUuid = UUID.randomUUID(),
                playerAlias = "Player",
                bannerUuid = null,
                bannerAlias = null,
                reason = "Original",
                additionalInfo = null,
                createdAt = now,
            )
            val storedOriginalBan = store.createBanAndOutboxEvent(originalBan) { banEvent(it) }
            val unbanEventId = UUID.randomUUID()
            store.unbanAndCreateOutboxEvent(
                eventId = unbanEventId,
                playerUuid = originalBan.playerUuid,
                playerAlias = originalBan.playerAlias,
                unbannedAt = now.plusSeconds(1),
            ) { banEvent(it, "ban.unban", unbanEventId) }
            val newerBan = store.createBanAndOutboxEvent(
                originalBan.copy(
                    eventId = UUID.randomUUID(),
                    reason = "Newer",
                    createdAt = now.plusSeconds(2),
                ),
            ) { banEvent(it) }
            val api = mock<UuidBanHttpService>()
            whenever(api.createEvent(any())).thenReturn(
                JsonParser.parseString(
                    """{"status":"stale","state_version":${newerBan.stateVersion},"is_banned":true}""",
                ),
            )
            val handler = BanOutboxHandler(
                api,
                store,
                Logger.getLogger("SqliteFeatureStoreTest"),
                Clock.fixed(now.plusSeconds(3), ZoneOffset.UTC),
            )

            assertEquals(
                OutboxDelivery.Delivered,
                handler.deliver(store.findById(storedOriginalBan.eventId)!!),
            )
            val activeBan = store.findActiveByUuid(originalBan.playerUuid, now.plusSeconds(3))
            assertNotNull(activeBan)
            assertEquals(newerBan.stateVersion, activeBan?.stateVersion)
            assertEquals(BanSyncStatus.PENDING_SYNC, activeBan?.syncStatus)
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
            store.createBanAndOutboxEvent(ban) { banEvent(it) }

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

    private fun clientVersion(instant: Instant): Long {
        val epochMicroseconds = (instant.epochSecond * 1_000_000) + (instant.nano / 1_000)

        return epochMicroseconds * 2
    }

    private fun banEvent(
        ban: LocalBan,
        eventType: String = "ban.create",
        eventId: UUID = ban.eventId,
    ) = OutboxEvent(
        id = eventId,
        eventType = eventType,
        payload = """
            {"event_id":"$eventId","event_type":"$eventType","payload":{
                "banned_uuid":"${ban.playerUuid}","banned_alias":"${ban.playerAlias}",
                "state_version":${ban.stateVersion},"unbanned_at":${ban.unbannedAt?.let { "\"$it\"" } ?: "null"}
            }}
        """.trimIndent(),
        payloadVersion = 1,
        createdAt = ban.createdAt,
    )
}
