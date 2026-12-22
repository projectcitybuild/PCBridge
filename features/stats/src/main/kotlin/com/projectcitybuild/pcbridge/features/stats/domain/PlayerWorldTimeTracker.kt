package com.projectcitybuild.pcbridge.features.stats.domain

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner
import org.bukkit.GameMode
import java.util.UUID
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner.GameMode as ApiGameMode

internal class PlayerWorldTimeTracker(
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private val lock = Any()
    private val active = mutableMapOf<UUID, ActiveInterval>()
    private val pendingMillis = mutableMapOf<WorldTimeKey, Long>()

    fun update(
        playerUuid: UUID,
        worldUuid: UUID,
        gameMode: GameMode,
    ) = synchronized(lock) {
        val mode = gameMode.apiValue()
        val current = active[playerUuid]
        if (current?.worldUuid == worldUuid && current.gameMode == mode) {
            return@synchronized
        }
        val now = nanoTime()
        current?.let { closeInterval(playerUuid, it, now) }
        active.remove(playerUuid)
        active[playerUuid] = ActiveInterval(worldUuid, mode, now)
    }

    fun stop(playerUuid: UUID) = synchronized(lock) {
        active.remove(playerUuid)?.let { closeInterval(playerUuid, it, nanoTime()) }
    }

    fun stopAll() = synchronized(lock) {
        val now = nanoTime()
        active.toMap().forEach { (playerUuid, interval) ->
            closeInterval(playerUuid, interval, now)
        }
        active.clear()
    }

    fun takeWholeSeconds(): List<StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner> = synchronized(lock) {
        checkpointActiveIntervals()
        val increments = mutableListOf<StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner>()
        val iterator = pendingMillis.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val key = entry.key
            val millis = entry.value
            val seconds = millis / MILLIS_PER_SECOND
            if (seconds == 0L) continue

            var remainingSeconds = seconds
            while (remainingSeconds > 0) {
                val incrementSeconds = minOf(remainingSeconds, MAX_INCREMENT_SECONDS)
                increments += key.toIncrement(incrementSeconds)
                remainingSeconds -= incrementSeconds
            }

            val remainingMillis = millis - seconds * MILLIS_PER_SECOND
            if (remainingMillis == 0L) {
                iterator.remove()
            } else {
                entry.setValue(remainingMillis)
            }
        }
        increments
    }

    fun restore(increments: List<StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner>) = synchronized(lock) {
        increments.forEach { increment ->
            val key = WorldTimeKey(
                playerUuid = increment.playerUuid,
                worldUuid = increment.worldUuid,
                gameMode = increment.gameMode,
            )
            pendingMillis[key] = (pendingMillis[key] ?: 0) + increment.durationSeconds * MILLIS_PER_SECOND
        }
    }

    fun pendingEntryCount(): Int = synchronized(lock) {
        pendingMillis.size + active.size
    }

    private fun checkpointActiveIntervals() {
        val now = nanoTime()
        active.forEach { (playerUuid, interval) ->
            val elapsedNanos = now - interval.lastCheckpointNanos
            val elapsedMillis = elapsedNanos.coerceAtLeast(0) / NANOS_PER_MILLISECOND
            if (elapsedMillis > 0) {
                addMillis(WorldTimeKey(playerUuid, interval.worldUuid, interval.gameMode), elapsedMillis)
                interval.lastCheckpointNanos += elapsedMillis * NANOS_PER_MILLISECOND
            }
        }
    }

    private fun closeInterval(
        playerUuid: UUID,
        interval: ActiveInterval,
        now: Long,
    ) {
        val elapsedMillis = (now - interval.lastCheckpointNanos).coerceAtLeast(0) / NANOS_PER_MILLISECOND
        if (elapsedMillis > 0) {
            addMillis(WorldTimeKey(playerUuid, interval.worldUuid, interval.gameMode), elapsedMillis)
        }
    }

    private fun addMillis(
        key: WorldTimeKey,
        millis: Long,
    ) {
        pendingMillis[key] = (pendingMillis[key] ?: 0) + millis
    }

    private fun WorldTimeKey.toIncrement(seconds: Long) = StoreMinecraftPlayerWorldTimesRequestPayloadIncrementsInner(
        playerUuid = playerUuid,
        worldUuid = worldUuid,
        gameMode = gameMode,
        durationSeconds = seconds,
    )

    private fun GameMode.apiValue() = when (this) {
        GameMode.SURVIVAL -> ApiGameMode.survival
        GameMode.CREATIVE -> ApiGameMode.creative
        GameMode.ADVENTURE -> ApiGameMode.adventure
        GameMode.SPECTATOR -> ApiGameMode.spectator
    }

    private data class ActiveInterval(
        val worldUuid: UUID,
        val gameMode: ApiGameMode,
        var lastCheckpointNanos: Long,
    )

    private data class WorldTimeKey(
        val playerUuid: UUID,
        val worldUuid: UUID,
        val gameMode: ApiGameMode,
    )

    private companion object {
        const val NANOS_PER_MILLISECOND = 1_000_000L
        const val MILLIS_PER_SECOND = 1_000L
        const val MAX_INCREMENT_SECONDS = 2_592_000L
    }
}
