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
            assertTrue(store.claim(event.id, now, now.plusSeconds(5)))
        }

        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val recoveredAt = now.plusSeconds(6)
            assertNotNull(store.findById(event.id))
            store.recoverExpiredLeases(recoveredAt)
            assertEquals(OutboxStatus.PENDING, store.findById(event.id)?.status)
            assertTrue(store.claim(event.id, recoveredAt, recoveredAt.plusSeconds(30)))
            assertFalse(store.claim(event.id, recoveredAt, recoveredAt.plusSeconds(30)))
        }
    }

    @Test
    fun `failed outbox event remains inspectable and can be replayed`() = runTest {
        SqlitePersistenceStore(tempDir.resolve("pcbridge.db")).use { database ->
            val store = SqliteOutboxStore(database)
            val now = Instant.parse("2026-01-01T00:00:00Z")
            val event = event(now)
            store.enqueue(event)
            assertTrue(store.claim(event.id, now, now.plusSeconds(30)))
            store.markFailed(event.id, "Permanent rejection")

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

            assertEquals(1, claims.count { it })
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
