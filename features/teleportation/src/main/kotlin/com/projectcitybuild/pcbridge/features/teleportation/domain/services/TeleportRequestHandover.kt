package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportRequest
import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bukkit.Server
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/**
 * Gives the pending teleport requests to the next engine in a hot reload.
 */
class TeleportRequestHandover(
    private val requestService: TeleportRequestService,
    private val teleportService: TeleportService,
    private val server: Server,
    private val minecraftDispatcher: () -> CoroutineContext,
) : EngineStateHandover {
    override val handoverKey = "teleportation.requests.v2"

    override fun exportState(): String? {
        val requests = requestService.snapshot()
        if (requests.isEmpty()) return null
        return Json.encodeToString(requests.map(TeleportRequestRecord::from))
    }

    override suspend fun restoreState(state: String) {
        val requests = Json.decodeFromString<List<TeleportRequestRecord>>(state).map { it.toRequest() }

        val (kept, departed) = withContext(minecraftDispatcher()) {
            requests.partition { request ->
                request.participants.keys.all { server.getPlayer(it) != null }
            }
        }
        val restored = requestService.restore(kept)
        restored.forEach(teleportService::scheduleExpiration)

        // A player left during the swap. Tell the other players, as when a
        // player disconnects.
        withContext(minecraftDispatcher()) {
            departed.forEach { request ->
                val (online, offline) = request.participants.entries.partition { server.getPlayer(it.key) != null }
                online.forEach { (playerId, _) ->
                    server.getPlayer(playerId)?.sendMessage(
                        l10n.teleportation.teleportRequestDisconnected(offline.first().value),
                    )
                }
            }
        }
        log.info { "Restored ${restored.size} teleport requests from the previous engine" }
    }

    @Serializable
    private data class TeleportRequestRecord(
        val requesterId: String,
        val requesterName: String,
        val targetId: String,
        val targetName: String,
        val createdAt: String,
        val expiresAt: String,
        val silent: Boolean,
        val direction: String,
        val blocksRequester: Boolean,
        val destinationId: String? = null,
        val destinationName: String? = null,
    ) {
        fun toRequest() = TeleportRequest(
            requesterId = UUID.fromString(requesterId),
            requesterName = requesterName,
            targetId = UUID.fromString(targetId),
            targetName = targetName,
            createdAt = Instant.parse(createdAt),
            expiresAt = Instant.parse(expiresAt),
            silent = silent,
            direction = TeleportRequest.Direction.valueOf(direction),
            blocksRequester = blocksRequester,
            destinationId = destinationId?.let(UUID::fromString),
            destinationName = destinationName,
        )

        companion object {
            fun from(request: TeleportRequest) = TeleportRequestRecord(
                requesterId = request.requesterId.toString(),
                requesterName = request.requesterName,
                targetId = request.targetId.toString(),
                targetName = request.targetName,
                createdAt = request.createdAt.toString(),
                expiresAt = request.expiresAt.toString(),
                silent = request.silent,
                direction = request.direction.name,
                blocksRequester = request.blocksRequester,
                destinationId = request.destinationId?.toString(),
                destinationName = request.destinationName,
            )
        }
    }
}
