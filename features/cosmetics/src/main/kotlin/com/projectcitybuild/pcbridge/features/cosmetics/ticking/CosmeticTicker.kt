package com.projectcitybuild.pcbridge.features.cosmetics.ticking

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.withContext
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/**
 * The one loop for all cosmetics.
 *
 * It uses the scheduler of the server and not SpigotTimer. SpigotTimer waits for
 * the main thread and then for the interval, thus the frames would be too slow
 * for a smooth movement.
 */
class CosmeticTicker(
    private val server: Server,
    private val audience: CosmeticAudience,
    private val plugin: Plugin,
    private val errorTracker: ErrorTracker,
    private val minecraftDispatcher: () -> CoroutineContext,
    handlers: () -> List<CosmeticTickHandler>,
) : BackgroundService {
    // After the service that removes the entities, thus this stops first.
    override val priority = 600

    private val handlers by lazy(handlers)
    private val failing = mutableSetOf<CosmeticTickHandler>()
    private var previousPositions: Map<Int, Position> = emptyMap()
    private var frameNumber = 0L
    private var task: BukkitTask? = null

    override suspend fun start(reason: StartReason) {
        task = server.scheduler.runTaskTimer(plugin, Runnable { tick() }, INTERVAL_TICKS, INTERVAL_TICKS)
    }

    override suspend fun stop(reason: ShutdownReason) {
        // When the server stops, the players disconnect and the main thread
        // cannot do more work.
        if (reason != ShutdownReason.ENGINE_SWAP) return

        withContext(minecraftDispatcher()) {
            task?.cancel()
            handlers.forEach { handler -> runSafely(handler) { handler.stop() } }
        }
    }

    private fun tick() {
        val players = server.onlinePlayers.map { it.toFramePlayer() }
        previousPositions = players.associate { it.player.entityId to it.location.toPosition() }
        val frame = CosmeticFrame(
            number = frameNumber++,
            load = CosmeticLoad.of(server.averageTickTime),
            players = players,
        )
        handlers.forEach { handler -> runSafely(handler) { handler.tick(frame) } }
    }

    private fun Player.toFramePlayer(): FramePlayer {
        val current = location
        val hasMoved = previousPositions[entityId]?.isFarFrom(current.toPosition()) ?: false
        return FramePlayer(this, current, Movement.of(this, hasMoved), audience)
    }

    /**
     * Do not keep a [Location], because it causes a failure after its world is
     * unloaded.
     */
    private data class Position(
        val worldId: UUID?,
        val x: Double,
        val y: Double,
        val z: Double,
    ) {
        fun isFarFrom(other: Position): Boolean {
            if (worldId != other.worldId) return true
            val dx = x - other.x
            val dy = y - other.y
            val dz = z - other.z
            return dx * dx + dy * dy + dz * dz > MIN_MOVE_SQUARED
        }
    }

    private fun Location.toPosition() = Position(world?.uid, x, y, z)

    /**
     * A failure in one feature must not stop the others. Reports only the first
     * failure, because the same failure can occur in each frame.
     */
    private fun runSafely(
        handler: CosmeticTickHandler,
        work: () -> Unit,
    ) {
        try {
            work()
            failing.remove(handler)
        } catch (failure: Exception) {
            if (!failing.add(handler)) return
            logSync.error(failure) { "Could not show the cosmetics of ${handler::class.simpleName}" }
            errorTracker.reportSafely(failure)
        }
    }

    private companion object {
        const val INTERVAL_TICKS = 2L
        const val MIN_MOVE_SQUARED = 0.05 * 0.05
    }
}
