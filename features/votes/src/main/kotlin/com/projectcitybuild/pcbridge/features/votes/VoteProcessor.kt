package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.MinecraftVoteRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.bukkit.Server
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.CoroutineContext

class VoteProcessor(
    private val playerLookup: PlayerLookup,
    private val voteHttpService: VoteHttpService,
    private val server: Server,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val logger: Logger,
) {
    suspend fun process(vote: Vote) {
        val playerUuid = try {
            playerLookup.findUuid(vote.username)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            logger.log(Level.WARNING, "Could not resolve the player for a received vote", failure)
            return
        }

        if (playerUuid == null) {
            logger.warning("Could not resolve the player for a received vote")
            return
        }

        val request = MinecraftVoteRequest(
            eventId = UUID.randomUUID().toString(),
            playerUuid = playerUuid.toString(),
            username = vote.username,
            serviceName = vote.serviceName,
            address = vote.address,
            timestamp = vote.timestamp,
            additionalData = vote.additionalData,
        )

        try {
            withContext(minecraftDispatcher()) {
                server.broadcast(l10n.votes.announcement(vote.username, vote.serviceName))
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            logger.log(Level.WARNING, "Could not broadcast a received vote", failure)
        }

        try {
            voteHttpService.record(request)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            logger.log(Level.WARNING, "Could not submit a received vote to the web API", failure)
        }
    }
}
