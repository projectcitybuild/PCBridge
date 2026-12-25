package com.projectcitybuild.pcbridge.platform.paper.cooldowns

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bukkit.entity.Player
import java.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class Cooldown(
    private val timer: SpigotTimer,
    private val clock: Clock = Clock.systemUTC(),
) : EngineStateHandover {
    private data class Entry(
        val startedAt: TimeSource.Monotonic.ValueTimeMark,
        val duration: Duration,
    )

    private val timeSource = TimeSource.Monotonic
    private val lock = Any()
    private val cooldowns = mutableMapOf<String, Entry>()

    fun throttle(
        duration: Duration,
        identifier: String,
    ) {
        synchronized(lock) {
            val cooldown = cooldowns[identifier]
            if (cooldown != null && cooldown.startedAt.elapsedNow() < duration) {
                throw CooldownException(
                    remainingTime = duration - cooldown.startedAt.elapsedNow(),
                )
            }
            cooldowns[identifier] = Entry(startedAt = timeSource.markNow(), duration = duration)
        }
        scheduleExpiry(identifier, duration)

        logSync.debug { "Registered cooldown ($identifier). Expires in ${duration.inWholeMilliseconds} ms" }
    }

    fun throttle(
        duration: Duration,
        player: Player,
        identifier: String,
    ) = throttle(
        duration = duration,
        identifier = "${player.uniqueId}_$identifier",
    )

    override val handoverKey = "cooldowns.v1"

    override fun exportState(): String? {
        val exportedAt = clock.millis()
        val active = synchronized(lock) {
            cooldowns.mapNotNull { (identifier, entry) ->
                val remaining = entry.duration - entry.startedAt.elapsedNow()
                if (remaining.isPositive()) {
                    CooldownRecord(
                        identifier = identifier,
                        durationMillis = entry.duration.inWholeMilliseconds,
                        remainingMillis = remaining.inWholeMilliseconds,
                        exportedAtMillis = exportedAt,
                    )
                } else {
                    null
                }
            }
        }
        if (active.isEmpty()) return null
        return Json.encodeToString(active)
    }

    override suspend fun restoreState(state: String) {
        val records = Json.decodeFromString<List<CooldownRecord>>(state)
        records.forEach { record ->
            val duration = record.durationMillis.milliseconds
            // The cooldown continues while no engine is active.
            val interruption = record.exportedAtMillis?.let { clock.millis() - it } ?: 0
            val remaining = (record.remainingMillis - interruption.coerceAtLeast(0)).milliseconds
            if (!remaining.isPositive()) return@forEach
            synchronized(lock) {
                cooldowns[record.identifier] = Entry(
                    // The cooldown started (duration - remaining) ago.
                    startedAt = timeSource.markNow() - (duration - remaining),
                    duration = duration,
                )
            }
            scheduleExpiry(record.identifier, remaining)
        }
        logSync.info { "Restored ${records.size} cooldowns from the previous engine" }
    }

    private fun scheduleExpiry(
        identifier: String,
        delay: Duration,
    ) {
        timer.scheduleOnce(
            identifier = "cooldown:$identifier",
            delay = delay,
            work = {
                synchronized(lock) { cooldowns.remove(identifier) }
                logSync.debug { "Cooldown expired ($identifier)" }
            },
        )
    }

    @Serializable
    private data class CooldownRecord(
        val identifier: String,
        val durationMillis: Long,
        val remainingMillis: Long,
        // Null in the state of an engine that did not write it.
        val exportedAtMillis: Long? = null,
    )
}
