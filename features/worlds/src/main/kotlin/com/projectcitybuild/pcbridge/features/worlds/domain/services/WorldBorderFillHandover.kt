package com.projectcitybuild.pcbridge.features.worlds.domain.services

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/**
 * Gives the fill previews and the running fills to the next engine in a hot
 * reload. The next engine continues each running fill from the last chunk
 * that it checked.
 *
 * @param taskExecutor Runs each fill that continues in its own coroutine.
 */
class WorldBorderFillHandover(
    private val fillService: WorldBorderFillService,
    private val taskExecutor: CommandTaskExecutor,
) : EngineStateHandover {
    override val handoverKey = "worlds.border-fills.v1"

    override fun exportState(): String? {
        val handover = fillService.exportHandover()
        if (handover.previews.isEmpty() && handover.running.isEmpty()) return null
        return Json.encodeToString(
            FillHandoverRecord(
                previews = handover.previews.map {
                    PreviewRecord(
                        playerId = it.playerId.toString(),
                        worldId = it.worldId.toString(),
                        chunkCountUpperBound = it.chunkCountUpperBound,
                        remainingMillis = it.remaining.inWholeMilliseconds,
                    )
                },
                running = handover.running.map {
                    RunningRecord(
                        worldId = it.worldId.toString(),
                        ownerId = it.ownerId.toString(),
                        chunkCountUpperBound = it.chunkCountUpperBound,
                        checked = it.checked,
                        generated = it.generated,
                    )
                },
            ),
        )
    }

    override suspend fun restoreState(state: String) {
        val record = Json.decodeFromString<FillHandoverRecord>(state)
        fillService.restorePreviews(
            record.previews
                .filter { it.remainingMillis > 0 }
                .map {
                    FillHandover.Preview(
                        playerId = UUID.fromString(it.playerId),
                        worldId = UUID.fromString(it.worldId),
                        chunkCountUpperBound = it.chunkCountUpperBound,
                        remaining = it.remainingMillis.milliseconds,
                    )
                },
        )
        record.running.forEach {
            val running = FillHandover.Running(
                worldId = UUID.fromString(it.worldId),
                ownerId = UUID.fromString(it.ownerId),
                chunkCountUpperBound = it.chunkCountUpperBound,
                checked = it.checked,
                generated = it.generated,
            )
            taskExecutor.execute {
                if (!fillService.resume(running)) {
                    log.warn {
                        "Could not continue the world border fill of world ${running.worldId}: " +
                            "the world or its border is not available"
                    }
                }
            }
        }
        log.info { "Restored ${record.previews.size} fill previews and ${record.running.size} running fills from the previous engine" }
    }

    @Serializable
    private data class FillHandoverRecord(
        val previews: List<PreviewRecord>,
        val running: List<RunningRecord>,
    )

    @Serializable
    private data class PreviewRecord(
        val playerId: String,
        val worldId: String,
        val chunkCountUpperBound: Long,
        val remainingMillis: Long,
    )

    @Serializable
    private data class RunningRecord(
        val worldId: String,
        val ownerId: String,
        val chunkCountUpperBound: Long,
        val checked: Long,
        val generated: Long,
    )
}
