package com.projectcitybuild.pcbridge.features.stats.domain

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerKill
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerStats
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.WorldTimeIncrement
import com.projectcitybuild.pcbridge.features.stats.domain.repositories.StatsRepository
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import org.bukkit.GameMode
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

class StatsCollector(
    private val statsRepository: StatsRepository,
    private val remoteConfig: RemoteConfig,
    private val errorTracker: ErrorTracker,
) {
    private val statsLock = Any()
    private val stats = mutableMapOf<UUID, CollectedStats>()
    private val playerKills = mutableListOf<PlayerKill>()
    internal val worldTimeTracker = PlayerWorldTimeTracker()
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
    ) = worldTimeTracker.update(playerUuid, worldUuid, gameMode)

    fun stopWorldTime(playerUuid: UUID) = worldTimeTracker.stop(playerUuid)

    private fun update(
        playerUuid: UUID,
        change: CollectedStats.() -> CollectedStats,
    ) {
        synchronized(statsLock) {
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
        } finally {
            worldTimeTracker.stopAll()
            scopeJob.cancel()
        }
    }

    suspend fun stop() {
        stopCollection()
        flush()
        logSync.info { "Stats collector stopped" }
    }

    /**
     * Detached batches are restored on failure. A request may have reached the server
     * before a transport failure, so retries can duplicate delivery on non-idempotent endpoints.
     */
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
                log.trace { "Sending stats ($batch)" }

                try {
                    statsRepository.increment(batch.mapKeys { it.key.toString() }.mapValues { it.value.toPlayerStats() })
                } catch (e: Throwable) {
                    synchronized(statsLock) {
                        batch.forEach { (playerUuid, detached) ->
                            val current = stats[playerUuid] ?: CollectedStats()
                            stats[playerUuid] = current + detached
                        }
                    }
                    reportFlushFailure(e)
                    throw e
                }
            }

            val detachedKills = synchronized(statsLock) {
                playerKills.toList().also { playerKills.clear() }
            }
            sendPlayerKills(detachedKills)

            val detachedWorldTimes = worldTimeTracker.takeWholeSeconds()
            sendWorldTimes(detachedWorldTimes)
        }
    }

    private suspend fun sendPlayerKills(kills: List<PlayerKill>) {
        kills.chunked(MAX_BATCH_SIZE).forEachIndexed { index, batch ->
            try {
                statsRepository.recordPlayerKills(batch)
            } catch (e: Throwable) {
                synchronized(statsLock) {
                    playerKills.addAll(kills.drop(index * MAX_BATCH_SIZE))
                }
                reportFlushFailure(e)
                throw e
            }
        }
    }

    private suspend fun sendWorldTimes(increments: List<WorldTimeIncrement>) {
        increments.chunked(MAX_BATCH_SIZE).forEachIndexed { index, batch ->
            try {
                statsRepository.incrementWorldTimes(batch)
            } catch (e: Throwable) {
                worldTimeTracker.restore(increments.drop(index * MAX_BATCH_SIZE))
                reportFlushFailure(e)
                throw e
            }
        }
    }

    private fun reportFlushFailure(failure: Throwable) {
        if (failure !is CancellationException) {
            errorTracker.reportSafely(failure)
        }
    }

    private companion object {
        const val MAX_BATCH_SIZE = 100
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

private fun CollectedStats.toPlayerStats() = PlayerStats(
    blocksPlaced = blocksPlaced,
    blocksDestroyed = blocksDestroyed,
    afkTime = afkTime,
    blocksTravelled = blocksTravelled.toLong(),
    deaths = deaths,
    mobKills = mobKills,
    playerKills = playerKills,
)
