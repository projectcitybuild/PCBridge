package com.projectcitybuild.pcbridge.features.stats.domain

import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKill
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimeIncrement
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.bukkit.GameMode
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

data class CollectedStats(
    val blocksPlaced: Long = 0,
    val blocksDestroyed: Long = 0,
    val afkTime: Long = 0,
    val blocksTravelled: Double = 0.0,
    val deaths: Long = 0,
    val mobKills: Long = 0,
    val playerKills: Long = 0,
)

/**
 * Stats are held in memory until a scheduled or shutdown flush commits them to the outbox.
 * A crash can lose increments since the last successful enqueue. With healthy storage, this
 * window is normally one collection interval plus scheduler delay; storage failures extend it
 * without a fixed upper bound.
 */
class StatsCollector(
    private val outbox: ReliableEventOutbox,
    private val remoteConfig: RemoteConfig,
    private val errorTracker: ErrorTracker,
    nanoTime: () -> Long = System::nanoTime,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val statsLock = Any()
    private val stats = mutableMapOf<UUID, CollectedStats>()
    private val playerKills = mutableListOf<PlayerKill>()
    internal val worldTimeTracker = PlayerWorldTimeTracker(nanoTime)
    private var pendingSince: Instant? = null
    private var consecutiveFlushFailures = 0
    private val flushMutex = Mutex()
    private val scopeJob = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + scopeJob)
    private var job: Job? = null

    fun blockPlaced(playerUuid: UUID) = update(playerUuid) {
        copy(blocksPlaced = blocksPlaced + 1)
    }

    fun blockDestroyed(playerUuid: UUID) = update(playerUuid) {
        copy(blocksDestroyed = blocksDestroyed + 1)
    }

    fun afkEnded(
        playerUuid: UUID,
        duration: Duration,
    ) = update(playerUuid) {
        copy(afkTime = afkTime + duration.seconds)
    }

    fun blocksTravelled(
        playerUuid: UUID,
        distance: Double,
    ) = update(playerUuid) {
        copy(blocksTravelled = blocksTravelled + distance)
    }

    fun died(playerUuid: UUID) = update(playerUuid) {
        copy(deaths = deaths + 1)
    }

    fun mobKilled(playerUuid: UUID) = update(playerUuid) {
        copy(mobKills = mobKills + 1)
    }

    fun playerKilled(playerUuid: UUID) = update(playerUuid) {
        copy(playerKills = playerKills + 1)
    }

    fun recordPlayerKill(
        attackerUuid: UUID,
        victimUuid: UUID,
        weapon: String?,
        killedAt: Instant = Instant.now(),
    ) {
        synchronized(statsLock) {
            markPending()
            playerKills += PlayerKill(
                eventId = UUID.randomUUID().toString(),
                attackerUuid = attackerUuid.toString(),
                victimUuid = victimUuid.toString(),
                weapon = weapon,
                killedAt = killedAt,
            )
        }
    }

    fun updateWorldTime(
        playerUuid: UUID,
        worldUuid: UUID,
        gameMode: GameMode,
    ) {
        worldTimeTracker.update(playerUuid, worldUuid, gameMode)
        synchronized(statsLock) { markPending() }
    }

    fun stopWorldTime(playerUuid: UUID) {
        worldTimeTracker.stop(playerUuid)
        synchronized(statsLock) { markPending() }
    }

    private fun update(
        playerUuid: UUID,
        change: CollectedStats.() -> CollectedStats,
    ) {
        synchronized(statsLock) {
            markPending()
            stats[playerUuid] = (stats[playerUuid] ?: CollectedStats()).change()
        }
    }

    fun start() {
        check(scopeJob.isActive) { "StatsCollector has been shut down" }
        if (job?.isActive == true) return

        logSync.info { "Stats collector started" }
        job = scope.launch {
            while (isActive) {
                val interval = remoteConfig.latest.config.statCollectionIntervalSeconds
                delay(interval.seconds)
                try {
                    flush()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.error(e) { "Failed to flush collected stats; the batch will be retried" }
                }
            }
        }
    }

    suspend fun stopCollection() {
        job?.cancelAndJoin()
        job = null
        logSync.info { "Stats collection stopped" }
    }

    suspend fun shutdown() {
        try {
            stopCollection()
            worldTimeTracker.stopAll()
            flush()
        } finally {
            scopeJob.cancel()
        }
    }

    suspend fun flush() {
        flushMutex.withLock {
            val batch = synchronized(statsLock) {
                val batch = mutableMapOf<UUID, CollectedStats>()
                val players = stats.keys.toList()
                players.forEach { playerUuid ->
                    val current = stats.getValue(playerUuid)
                    val travelledWholeBlocks = current.blocksTravelled.toLong()
                    val detached = current.copy(blocksTravelled = travelledWholeBlocks.toDouble())
                    val remaining = current.copy(
                        blocksPlaced = 0,
                        blocksDestroyed = 0,
                        afkTime = 0,
                        blocksTravelled = current.blocksTravelled - travelledWholeBlocks,
                        deaths = 0,
                        mobKills = 0,
                        playerKills = 0,
                    )

                    if (remaining.isEmpty()) {
                        stats.remove(playerUuid)
                    } else {
                        stats[playerUuid] = remaining
                    }
                    if (!detached.isEmpty()) {
                        batch[playerUuid] = detached
                    }
                }
                batch
            }
            if (batch.isNotEmpty()) {
                log.trace { "Queuing stats ($batch)" }
                try {
                    outbox.enqueue(batch.toOutboxEvent())
                } catch (failure: Throwable) {
                    synchronized(statsLock) {
                        batch.forEach { (playerUuid, detached) ->
                            val current = stats[playerUuid] ?: CollectedStats()
                            stats[playerUuid] = current + detached
                        }
                    }
                    reportFlushFailure(failure)
                    throw failure
                }
            }

            val detachedKills = synchronized(statsLock) {
                playerKills.toList().also { playerKills.clear() }
            }
            enqueuePlayerKills(detachedKills)

            val detachedWorldTimes = worldTimeTracker.takeWholeSeconds()
            enqueueWorldTimes(detachedWorldTimes)
            synchronized(statsLock) {
                consecutiveFlushFailures = 0
                if (stats.isEmpty() && playerKills.isEmpty() && worldTimeTracker.pendingEntryCount() == 0) {
                    pendingSince = null
                } else {
                    pendingSince = clock.instant()
                }
            }
        }
    }

    private suspend fun enqueuePlayerKills(kills: List<PlayerKill>) {
        kills.forEachIndexed { index, kill ->
            try {
                outbox.enqueue(kill.toOutboxEvent())
            } catch (failure: Throwable) {
                synchronized(statsLock) {
                    playerKills.addAll(0, kills.drop(index))
                }
                reportFlushFailure(failure)
                throw failure
            }
        }
    }

    private suspend fun enqueueWorldTimes(increments: List<WorldTimeIncrement>) {
        increments.chunked(MAX_BATCH_SIZE).forEachIndexed { index, batch ->
            try {
                outbox.enqueue(batch.toOutboxEvent())
            } catch (failure: Throwable) {
                worldTimeTracker.restore(increments.drop(index * MAX_BATCH_SIZE))
                reportFlushFailure(failure)
                throw failure
            }
        }
    }

    private fun Map<UUID, CollectedStats>.toOutboxEvent(): OutboxEvent {
        val eventId = UUID.randomUUID()
        val players = JsonObject()
        forEach { (playerUuid, collected) ->
            players.add(
                playerUuid.toString(),
                JsonObject().apply {
                    addProperty("blocks_placed", collected.blocksPlaced)
                    addProperty("blocks_destroyed", collected.blocksDestroyed)
                    addProperty("afk_time", collected.afkTime)
                    addProperty("blocks_travelled", collected.blocksTravelled.toLong())
                    addProperty("deaths", collected.deaths)
                    addProperty("mob_kills", collected.mobKills)
                    addProperty("player_kills", collected.playerKills)
                },
            )
        }
        return outboxEvent(
            id = eventId,
            eventType = PLAYER_STATS_EVENT_TYPE,
            payload = JsonObject().apply { add("players", players) },
        )
    }

    private fun PlayerKill.toOutboxEvent(): OutboxEvent = outboxEvent(
        id = UUID.fromString(eventId),
        eventType = PLAYER_KILL_EVENT_TYPE,
        payload = JsonObject().apply {
            addProperty("attacker_uuid", attackerUuid)
            addProperty("victim_uuid", victimUuid)
            if (weapon == null) add("weapon", JsonNull.INSTANCE) else addProperty("weapon", weapon)
            addProperty("killed_at", killedAt.toString())
        },
    )

    private fun List<WorldTimeIncrement>.toOutboxEvent(): OutboxEvent {
        val eventId = UUID.randomUUID()
        val increments = JsonArray().apply {
            this@toOutboxEvent.forEach { increment ->
                add(
                    JsonObject().apply {
                        addProperty("player_uuid", increment.playerUuid)
                        addProperty("world_uuid", increment.worldUuid)
                        addProperty("game_mode", increment.gameMode)
                        addProperty("duration_seconds", increment.durationSeconds)
                    },
                )
            }
        }
        return outboxEvent(
            id = eventId,
            eventType = WORLD_TIME_EVENT_TYPE,
            payload = JsonObject().apply { add("increments", increments) },
        )
    }

    private fun outboxEvent(
        id: UUID,
        eventType: String,
        payload: JsonObject,
    ): OutboxEvent {
        val now = Instant.now()
        val envelope = JsonObject().apply {
            addProperty("event_id", id.toString())
            addProperty("event_type", eventType)
            add("payload", payload)
        }
        return OutboxEvent(
            id = id,
            eventType = eventType,
            payload = envelope.toString(),
            payloadVersion = PAYLOAD_VERSION,
            createdAt = now,
            nextAttemptAt = now,
        )
    }

    private fun reportFlushFailure(failure: Throwable) {
        if (failure !is CancellationException) {
            val pending = synchronized(statsLock) {
                consecutiveFlushFailures += 1
                val age = pendingSince?.let { Duration.between(it, clock.instant()).coerceAtLeast(Duration.ZERO) }
                "players=${stats.size}, player_kills=${playerKills.size}, " +
                    "world_time_entries=${worldTimeTracker.pendingEntryCount()}, " +
                    "oldest_age_seconds=${age?.seconds ?: 0}, failures=$consecutiveFlushFailures"
            }
            logSync.error(failure) { "Stats flush failed; retained in memory for retry ($pending)" }
            errorTracker.reportSafely(failure)
        }
    }

    private fun markPending() {
        if (pendingSince == null) {
            pendingSince = clock.instant()
        }
    }

    private companion object {
        const val MAX_BATCH_SIZE = 100
        const val PAYLOAD_VERSION = 1
        const val PLAYER_STATS_EVENT_TYPE = "minecraft.player_stats"
        const val PLAYER_KILL_EVENT_TYPE = "minecraft.player_kill"
        const val WORLD_TIME_EVENT_TYPE = "minecraft.player_world_time"
    }
}

private operator fun CollectedStats.plus(other: CollectedStats) = CollectedStats(
    blocksPlaced = blocksPlaced + other.blocksPlaced,
    blocksDestroyed = blocksDestroyed + other.blocksDestroyed,
    afkTime = afkTime + other.afkTime,
    blocksTravelled = blocksTravelled + other.blocksTravelled,
    deaths = deaths + other.deaths,
    mobKills = mobKills + other.mobKills,
    playerKills = playerKills + other.playerKills,
)

private fun CollectedStats.isEmpty() = blocksPlaced == 0L &&
    blocksDestroyed == 0L &&
    afkTime == 0L &&
    blocksTravelled == 0.0 &&
    deaths == 0L &&
    mobKills == 0L &&
    playerKills == 0L
