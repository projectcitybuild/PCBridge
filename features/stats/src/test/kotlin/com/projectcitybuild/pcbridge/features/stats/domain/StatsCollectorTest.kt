package com.projectcitybuild.pcbridge.features.stats.domain

import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import kotlinx.coroutines.test.runTest
import org.bukkit.GameMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID

class StatsCollectorTest {
    @Test
    fun `aggregates player activity into one immutable outbox event`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val collector = collector(outbox)
        val playerUuid = UUID.randomUUID()

        collector.blockPlaced(playerUuid)
        collector.blockPlaced(playerUuid)
        collector.blockDestroyed(playerUuid)
        collector.afkEnded(playerUuid, java.time.Duration.ofSeconds(65))
        collector.blocksTravelled(playerUuid, 3.5)
        collector.died(playerUuid)
        collector.mobKilled(playerUuid)
        collector.playerKilled(playerUuid)
        collector.flush()
        collector.flush()

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        val envelope = JsonParser.parseString(event.firstValue.payload).asJsonObject
        val playerStats = envelope
            .getAsJsonObject("payload")
            .getAsJsonObject("players")
            .getAsJsonObject(playerUuid.toString())
        assertEquals(2, playerStats.get("blocks_placed").asLong)
        assertEquals(1, playerStats.get("blocks_destroyed").asLong)
        assertEquals(65, playerStats.get("afk_time").asLong)
        assertEquals(3, playerStats.get("blocks_travelled").asLong)
        assertEquals("minecraft.player_stats", event.firstValue.eventType)
        assertEquals(event.firstValue.id.toString(), envelope.get("event_id").asString)
    }

    @Test
    fun `retains fractional travel distance between flushes`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val collector = collector(outbox)
        val playerUuid = UUID.randomUUID()

        collector.blocksTravelled(playerUuid, 0.6)
        collector.flush()
        collector.blocksTravelled(playerUuid, 0.6)
        collector.flush()

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        val payload = JsonParser
            .parseString(event.firstValue.payload)
            .asJsonObject
            .getAsJsonObject("payload")
            .getAsJsonObject("players")
            .getAsJsonObject(playerUuid.toString())
        assertEquals(1, payload.get("blocks_travelled").asLong)
    }

    @Test
    fun `does not enqueue an empty batch`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)

        collector(outbox).flush()

        verify(outbox, times(0)).enqueue(any())
    }

    @Test
    fun `shutdown flushes pending stats`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val collector = collector(outbox)

        collector.blockPlaced(UUID.randomUUID())
        collector.shutdown()

        verify(outbox).enqueue(any())
    }

    @Test
    fun `restores stats when durable enqueue fails`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val errorTracker = mock(ErrorTracker::class.java)
        val collector = collector(outbox, errorTracker)
        val playerUuid = UUID.randomUUID()
        val failure = IllegalStateException("database unavailable")
        var fail = true
        doAnswer {
            if (fail) throw failure
            null
        }.whenever(outbox).enqueue(any())

        collector.blockPlaced(playerUuid)
        assertSame(failure, runCatching { collector.flush() }.exceptionOrNull())
        fail = false
        collector.flush()

        val events = argumentCaptor<OutboxEvent>()
        verify(outbox, times(2)).enqueue(events.capture())
        val retried = JsonParser
            .parseString(events.secondValue.payload)
            .asJsonObject
            .getAsJsonObject("payload")
            .getAsJsonObject("players")
            .getAsJsonObject(playerUuid.toString())
        assertEquals(1, retried.get("blocks_placed").asLong)
        verify(errorTracker).reportSafely(failure)
    }

    @Test
    fun `retries each player kill with its original event id`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val collector = collector(outbox)
        val failure = IllegalStateException("database unavailable")
        var fail = true
        doAnswer {
            if (fail) throw failure
            null
        }.whenever(outbox).enqueue(any())
        collector.recordPlayerKill(UUID.randomUUID(), UUID.randomUUID(), "minecraft:bow", Instant.EPOCH)

        assertSame(failure, runCatching { collector.flush() }.exceptionOrNull())
        fail = false
        collector.flush()

        val events = argumentCaptor<OutboxEvent>()
        verify(outbox, times(2)).enqueue(events.capture())
        assertEquals(events.firstValue.id, events.secondValue.id)
        assertEquals("minecraft.player_kill", events.secondValue.eventType)
    }

    @Test
    fun `retry after a partial failure does not repeat stats and kills that were stored`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val collector = collector(outbox)
        val stored = mutableListOf<OutboxEvent>()
        var failNextKill = false
        doAnswer { invocation ->
            val event = invocation.getArgument<OutboxEvent>(0)
            if (event.eventType == "minecraft.player_kill") {
                check(!failNextKill) { "database unavailable" }
                failNextKill = true
            }
            stored += event
            null
        }.whenever(outbox).enqueue(any())
        val victims = listOf(UUID.randomUUID(), UUID.randomUUID())
        collector.blockPlaced(UUID.randomUUID())
        victims.forEach { collector.recordPlayerKill(UUID.randomUUID(), it, null, Instant.EPOCH) }

        assertTrue(runCatching { collector.flush() }.isFailure)
        failNextKill = false
        collector.flush()

        assertEquals(1, stored.count { it.eventType == "minecraft.player_stats" })
        assertEquals(
            victims.map { it.toString() },
            stored.filter { it.eventType == "minecraft.player_kill" }.map {
                JsonParser
                    .parseString(it.payload)
                    .asJsonObject
                    .getAsJsonObject("payload")
                    .get("victim_uuid")
                    .asString
            },
        )
    }

    @Test
    fun `world time event is persisted with the correct envelope`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()
        var now = 0L
        val collector = collector(outbox, nanoTime = { now })

        collector.updateWorldTime(playerUuid, worldUuid, GameMode.SURVIVAL)
        now = 3_000_000_000
        collector.flush()

        val event = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(event.capture())
        val envelope = JsonParser.parseString(event.firstValue.payload).asJsonObject
        assertEquals("minecraft.player_world_time", event.firstValue.eventType)
        assertEquals(event.firstValue.id.toString(), envelope.get("event_id").asString)
        assertEquals(
            3,
            envelope
                .getAsJsonObject("payload")
                .getAsJsonArray("increments")
                .first()
                .asJsonObject
                .get("duration_seconds")
                .asLong,
        )
    }

    @Test
    fun `restores world time when durable enqueue fails`() = runTest {
        val outbox = mock(ReliableEventOutbox::class.java)
        val errorTracker = mock(ErrorTracker::class.java)
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()
        var now = 0L
        val collector = collector(outbox, errorTracker, nanoTime = { now })
        val failure = IllegalStateException("database unavailable")
        var fail = true
        doAnswer {
            if (fail) throw failure
            null
        }.whenever(outbox).enqueue(any())

        collector.updateWorldTime(playerUuid, worldUuid, GameMode.SURVIVAL)
        now = 3_000_000_000
        assertSame(failure, runCatching { collector.flush() }.exceptionOrNull())
        fail = false
        collector.flush()

        val events = argumentCaptor<OutboxEvent>()
        verify(outbox, times(2)).enqueue(events.capture())
        val retriedIncrements = JsonParser
            .parseString(events.secondValue.payload)
            .asJsonObject
            .getAsJsonObject("payload")
            .getAsJsonArray("increments")
        assertEquals(3, retriedIncrements.first().asJsonObject.get("duration_seconds").asLong)
        verify(errorTracker).reportSafely(failure)
    }

    private fun collector(
        outbox: ReliableEventOutbox,
        errorTracker: ErrorTracker = mock(ErrorTracker::class.java),
        nanoTime: () -> Long = System::nanoTime,
    ) = StatsCollector(
        outbox = outbox,
        remoteConfig = mock(RemoteConfig::class.java),
        errorTracker = errorTracker,
        nanoTime = nanoTime,
    )
}
