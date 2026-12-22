package com.projectcitybuild.pcbridge.features.stats.domain

import org.bukkit.GameMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner.GameMode as ApiGameMode

class PlayerWorldTimeTrackerTest {
    @Test
    fun `world change closes the previous interval and starts the next`() {
        var now = 0L
        val tracker = PlayerWorldTimeTracker { now }
        val playerUuid = UUID.randomUUID()
        val firstWorldUuid = UUID.randomUUID()
        val secondWorldUuid = UUID.randomUUID()

        tracker.update(playerUuid, firstWorldUuid, GameMode.SURVIVAL)
        now = 3_500_000_000L
        tracker.update(playerUuid, secondWorldUuid, GameMode.SURVIVAL)
        now = 6_900_000_000L

        assertEquals(
            mapOf(firstWorldUuid to 3L, secondWorldUuid to 3L),
            tracker.takeWholeSeconds().associate { it.worldUuid to it.durationSeconds },
        )
    }

    @Test
    fun `game mode change closes the old mode and records the new mode`() {
        var now = 0L
        val tracker = PlayerWorldTimeTracker { now }
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()

        tracker.update(playerUuid, worldUuid, GameMode.SURVIVAL)
        now = 2_500_000_000L
        tracker.update(playerUuid, worldUuid, GameMode.CREATIVE)
        now = 4_000_000_000L

        assertEquals(
            mapOf(ApiGameMode.survival to 2L, ApiGameMode.creative to 1L),
            tracker.takeWholeSeconds().associate { it.gameMode to it.durationSeconds },
        )
    }

    @Test
    fun `disconnect finalizes time and offline time is not counted`() {
        var now = 0L
        val tracker = PlayerWorldTimeTracker { now }
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()

        tracker.update(playerUuid, worldUuid, GameMode.ADVENTURE)
        now = 2_500_000_000L
        tracker.stop(playerUuid)
        now = 20_000_000_000L
        assertEquals(2L, tracker.takeWholeSeconds().single().durationSeconds)

        tracker.update(playerUuid, worldUuid, GameMode.ADVENTURE)
        now = 21_000_000_000L
        assertEquals(1L, tracker.takeWholeSeconds().single().durationSeconds)
    }

    @Test
    fun `server shutdown finalizes every active interval`() {
        var now = 0L
        val tracker = PlayerWorldTimeTracker { now }
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()

        tracker.update(playerUuid, worldUuid, GameMode.SPECTATOR)
        now = 4_000_000_000L
        tracker.stopAll()
        now = 10_000_000_000L

        assertEquals(4L, tracker.takeWholeSeconds().single().durationSeconds)
        assertEquals(emptyList<Any>(), tracker.takeWholeSeconds())
    }

    @Test
    fun `fractional seconds carry across flushes`() {
        var now = 0L
        val tracker = PlayerWorldTimeTracker { now }
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()

        tracker.update(playerUuid, worldUuid, GameMode.SURVIVAL)
        now = 1_500_000_000L
        assertEquals(1L, tracker.takeWholeSeconds().single().durationSeconds)
        now = 2_000_000_000L
        assertEquals(1L, tracker.takeWholeSeconds().single().durationSeconds)
    }

    @Test
    fun `failed world-time batch can be restored for retry`() {
        var now = 0L
        val tracker = PlayerWorldTimeTracker { now }
        val playerUuid = UUID.randomUUID()
        val worldUuid = UUID.randomUUID()
        tracker.update(playerUuid, worldUuid, GameMode.SURVIVAL)
        now = 3_000_000_000L

        val failedBatch = tracker.takeWholeSeconds()
        tracker.restore(failedBatch)

        assertEquals(failedBatch, tracker.takeWholeSeconds())
    }
}
