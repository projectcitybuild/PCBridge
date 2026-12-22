package com.projectcitybuild.pcbridge.features.worlds.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.features.worlds.domain.data.WorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource.Monotonic.markNow

class WorldBorderFillService(
    private val worldBorderRepository: WorldBorderRepository,
    private val server: Server? = null,
) {
    private data class PendingFill(
        val worldId: UUID,
        val border: WorldBorder,
        val chunkCountUpperBound: Long,
        val expiresAt: TimeMark,
    )

    private data class ActiveFill(
        val job: Job,
        val chunkCountUpperBound: Long,
        val ownerId: UUID,
        var checked: Long = 0,
        var generated: Long = 0,
        var handedOver: Boolean = false,
    )

    private val pendingFills = mutableMapOf<UUID, PendingFill>()
    private val activeFills = mutableMapOf<UUID, ActiveFill>()

    fun onPlayerQuit(playerId: UUID) {
        pendingFills.remove(playerId)
    }

    fun onWorldUnload(worldId: UUID) {
        pendingFills.entries.removeIf { it.value.worldId == worldId }
        activeFills[worldId]?.job?.cancel(CancellationException("Fill world unloaded"))
    }

    fun preview(player: Player) {
        pendingFills.entries.removeIf {
            it.value.expiresAt.hasPassedNow()
        }
        val border = worldBorderRepository.get(player.world) ?: run {
            player.sendMessage(l10n.worlds.fillRequiresBorder)
            return
        }
        val chunkCountUpperBound = border.geometry.chunkCountUpperBound()
        if (chunkCountUpperBound > LARGE_FILL_WARNING_THRESHOLD) {
            player.sendMessage(l10n.worlds.fillLargeWarning(chunkCountUpperBound))
        }
        pendingFills[player.uniqueId] = PendingFill(
            worldId = player.world.uid,
            border = border,
            chunkCountUpperBound = chunkCountUpperBound,
            expiresAt = markNow() + CONFIRMATION_WINDOW,
        )
        player.sendMessage(l10n.worlds.fillPreview(chunkCountUpperBound, player.world.name))
    }

    suspend fun confirm(player: Player) {
        val pending = pendingFills.remove(player.uniqueId)
        if (pending == null || pending.expiresAt.hasPassedNow()) {
            player.sendMessage(l10n.worlds.fillPreviewMissing)
            return
        }
        if (pending.worldId != player.world.uid) {
            player.sendMessage(l10n.worlds.fillWrongWorld)
            return
        }
        if (worldBorderRepository.get(player.world) != pending.border) {
            player.sendMessage(l10n.worlds.fillBorderChanged)
            return
        }

        runFill(
            world = player.world,
            border = pending.border,
            chunkCountUpperBound = pending.chunkCountUpperBound,
            ownerId = player.uniqueId,
            notify = { message -> if (player.isOnline) player.sendMessage(message) },
            progress = FillProgress(),
        )
    }

    /**
     * Gets the previews and the running fills for the next engine.
     *
     * After this call, a running fill that stops does not tell the player that
     * it was cancelled, because the next engine continues it.
     */
    internal fun exportHandover(): FillHandover {
        pendingFills.entries.removeIf { it.value.expiresAt.hasPassedNow() }
        val previews = pendingFills.map { (playerId, pending) ->
            FillHandover.Preview(
                playerId = playerId,
                worldId = pending.worldId,
                chunkCountUpperBound = pending.chunkCountUpperBound,
                remaining = -pending.expiresAt.elapsedNow(),
            )
        }
        val running = activeFills.map { (worldId, activeFill) ->
            activeFill.handedOver = true
            FillHandover.Running(
                worldId = worldId,
                ownerId = activeFill.ownerId,
                chunkCountUpperBound = activeFill.chunkCountUpperBound,
                checked = activeFill.checked,
                generated = activeFill.generated,
            )
        }
        return FillHandover(previews, running)
    }

    /**
     * Adds the previews of a previous engine.
     */
    internal fun restorePreviews(previews: List<FillHandover.Preview>) {
        previews.forEach { preview ->
            val world = server?.getWorld(preview.worldId) ?: return@forEach
            val border = worldBorderRepository.get(world) ?: return@forEach
            pendingFills[preview.playerId] = PendingFill(
                worldId = preview.worldId,
                border = border,
                chunkCountUpperBound = preview.chunkCountUpperBound,
                expiresAt = markNow() + preview.remaining,
            )
        }
    }

    /**
     * Continues a fill that a previous engine started. Call this inside the
     * coroutine that runs the fill.
     *
     * @return false if the fill cannot continue, because the world or its
     * border is not available.
     */
    internal suspend fun resume(running: FillHandover.Running): Boolean {
        val world = server?.getWorld(running.worldId) ?: return false
        val border = worldBorderRepository.get(world) ?: return false
        val notify = { message: Component -> server.getPlayer(running.ownerId)?.sendMessage(message) ?: Unit }
        notify(l10n.worlds.fillResumed(running.checked, running.chunkCountUpperBound, running.generated))
        runFill(
            world = world,
            border = border,
            chunkCountUpperBound = running.chunkCountUpperBound,
            ownerId = running.ownerId,
            notify = notify,
            progress = FillProgress(checked = running.checked, generated = running.generated),
        )
        return true
    }

    private data class FillProgress(
        val checked: Long = 0,
        val generated: Long = 0,
    )

    private suspend fun runFill(
        world: World,
        border: WorldBorder,
        chunkCountUpperBound: Long,
        ownerId: UUID,
        notify: (Component) -> Unit,
        progress: FillProgress,
    ) {
        val activeFill = ActiveFill(
            job = currentCoroutineContext()[Job]
                ?: error("Border fill must run inside a coroutine job"),
            chunkCountUpperBound = chunkCountUpperBound,
            ownerId = ownerId,
            checked = progress.checked,
            generated = progress.generated,
        )
        if (activeFills.putIfAbsent(world.uid, activeFill) != null) {
            notify(l10n.worlds.fillAlreadyRunning)
            return
        }

        try {
            if (progress.checked == 0L) notify(l10n.worlds.fillStarted)

            // The order of the chunks is fixed, thus a fill that continues
            // skips the chunks that it checked before.
            for ((x, z) in border.geometry.chunkCoordinates().drop(progress.checked.toIntCapped())) {
                if (!worldHasBorder(world, border)) return notify(l10n.worlds.fillStoppedBorderChanged)

                val existingChunk = world.getChunkAtAsync(x, z, false).await()
                if (!worldHasBorder(world, border)) return notify(l10n.worlds.fillStoppedBorderChanged)

                if (existingChunk == null) {
                    world.getChunkAtAsync(x, z, true).await()
                    activeFill.generated++
                }
                // Count the chunk only after it exists. If the fill stops before
                // this, the next engine must do the chunk again.
                activeFill.checked++
                if (!worldHasBorder(world, border)) return notify(l10n.worlds.fillStoppedBorderChanged)

                if (activeFill.checked % CHUNKS_PER_BATCH == 0L) {
                    notify(
                        l10n.worlds.fillProgress(
                            activeFill.checked,
                            activeFill.chunkCountUpperBound,
                            activeFill.generated,
                        ),
                    )
                    delay(BATCH_DELAY)
                }
            }
            notify(
                l10n.worlds.fillComplete(
                    activeFill.checked,
                    activeFill.chunkCountUpperBound,
                    activeFill.generated,
                ),
            )
        } catch (cancelled: CancellationException) {
            if (!activeFill.handedOver) {
                notify(
                    l10n.worlds.fillCancelled(
                        activeFill.checked,
                        activeFill.chunkCountUpperBound,
                        activeFill.generated,
                    ),
                )
            }
            throw cancelled
        } catch (failure: Exception) {
            log.error(failure) { "World border fill failed for ${world.name}" }
            notify(l10n.worlds.fillFailed)
            throw failure
        } finally {
            if (activeFills[world.uid] === activeFill) {
                activeFills.remove(world.uid)
            }
        }
    }

    fun status(player: Player) {
        val activeFill = activeFills[player.world.uid]
        if (activeFill == null) {
            player.sendMessage(l10n.worlds.fillNoActiveJob)
            return
        }
        val state = when {
            activeFill.job.isCancelled -> "cancelling"
            activeFill.job.isActive -> "running"
            else -> "finishing"
        }
        player.sendMessage(
            l10n.worlds.fillStatus(
                activeFill.checked,
                activeFill.chunkCountUpperBound,
                activeFill.generated,
                state,
            ),
        )
    }

    fun cancel(player: Player) {
        val activeFill = activeFills[player.world.uid]
        if (activeFill == null) {
            player.sendMessage(l10n.worlds.fillNoActiveJob)
            return
        }
        activeFill.job.cancel(CancellationException("Cancelled by ${player.name}"))
        player.sendMessage(l10n.worlds.fillCancelRequested)
    }

    private fun worldHasBorder(
        world: World,
        border: WorldBorder,
    ): Boolean = worldBorderRepository.get(world) == border

    private fun Long.toIntCapped(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    companion object {
        const val LARGE_FILL_WARNING_THRESHOLD = 4_096L
        private const val CHUNKS_PER_BATCH = 256L
        private val BATCH_DELAY: Duration = 1.milliseconds
        private val CONFIRMATION_WINDOW: Duration = 60.seconds
    }
}
