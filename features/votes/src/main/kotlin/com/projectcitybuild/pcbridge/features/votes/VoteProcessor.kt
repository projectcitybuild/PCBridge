package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.MinecraftVoteRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteRecordResult
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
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
import kotlinx.coroutines.withContext
import org.bukkit.Server
import retrofit2.HttpException
import java.io.IOException
import java.util.ArrayDeque
import java.util.HashSet
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.CoroutineContext

class VoteProcessor internal constructor(
    private val playerLookup: PlayerLookup,
    private val voteHttpService: VoteHttpService,
    private val server: Server,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val logger: Logger,
    private val pendingVotes: PendingVoteStore,
) {
    private val processingMutex = Mutex()
    private val recentlyAcceptedEventIds = HashSet<String>()
    private val recentlyAcceptedOrder = ArrayDeque<String>()
    private var worker: Job? = null

    fun start() {
        if (worker?.isActive == true) return

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        logger.info(
            "Votifier retry worker started; ${pendingVotes.pendingCount()} pending and " +
                "${pendingVotes.failedCount()} permanently failed votes",
        )
        worker = scope.launch {
            while (isActive) {
                pendingVotes.due(pendingVotes.currentTimeMillis()).forEach { record ->
                    try {
                        processPending(record.eventId)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: VoteNotAcceptedException) {
                        // The failed attempt has already been persisted and logged.
                    } catch (failure: Exception) {
                        logger.log(Level.SEVERE, "Could not update the pending Votifier vote queue", failure)
                    }
                }
                delay(RETRY_SCAN_INTERVAL_MILLIS)
            }
        }
    }

    suspend fun stop() {
        val currentWorker = worker
        worker = null
        currentWorker?.cancelAndJoin()
        logger.info(
            "Votifier retry worker stopped; ${pendingVotes.pendingCount()} pending and " +
                "${pendingVotes.failedCount()} permanently failed votes remain",
        )
    }

    suspend fun process(vote: Vote) {
        val eventId = pendingVotes.eventIdFor(vote)
        processingMutex.withLock {
            if (eventId in recentlyAcceptedEventIds) return
            val record = pendingVotes.enqueue(vote)
            logger.info("Queued Votifier vote $eventId; ${pendingVotes.pendingCount()} pending")
            if (record.status == PendingVoteStatus.FAILED) {
                throw VoteNotAcceptedException()
            }
            processPendingLocked(record.eventId, processImmediately = true)
        }
    }

    private suspend fun processPending(
        eventId: String,
        processImmediately: Boolean = false,
    ) = processingMutex.withLock { processPendingLocked(eventId, processImmediately) }

    private suspend fun processPendingLocked(
        eventId: String,
        processImmediately: Boolean,
    ) {
        val record = pendingVotes.get(eventId) ?: return
        if (record.status == PendingVoteStatus.FAILED) throw VoteNotAcceptedException()
        if (!processImmediately && record.nextAttemptAtMillis > pendingVotes.currentTimeMillis()) return
        if (processImmediately && record.attempts > 0 &&
            record.nextAttemptAtMillis > pendingVotes.currentTimeMillis()
        ) {
            throw VoteNotAcceptedException()
        }

        val result = try {
            val playerUuid = playerLookup.findUuid(record.vote.username)
                ?: throw PermanentVoteFailure("player not found")
            voteHttpService.record(
                MinecraftVoteRequest(
                    eventId = record.eventId,
                    playerUuid = playerUuid.toString(),
                    username = record.vote.username,
                    serviceName = record.vote.serviceName,
                    address = record.vote.address,
                    timestamp = record.vote.timestamp,
                    additionalData = record.vote.additionalData,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            handleFailure(record, failure)
            throw VoteNotAcceptedException()
        }

        pendingVotes.remove(eventId)
        rememberAcceptedEventId(eventId)
        logger.info("Votifier vote accepted by the API; ${pendingVotes.pendingCount()} pending")

        if (result == VoteRecordResult.CREATED) {
            try {
                withContext(minecraftDispatcher()) {
                    server.broadcast(l10n.votes.announcement(record.vote.username, record.vote.serviceName))
                }
            } catch (failure: Exception) {
                // API recording is complete; announcement cancellation must not change vote acceptance.
                logger.warning("The vote was recorded, but its announcement failed (${failure.javaClass.simpleName})")
            }
        }
    }

    private fun rememberAcceptedEventId(eventId: String) {
        if (!recentlyAcceptedEventIds.add(eventId)) return
        recentlyAcceptedOrder.addLast(eventId)
        if (recentlyAcceptedOrder.size > RECENT_EVENT_ID_LIMIT) {
            recentlyAcceptedEventIds.remove(recentlyAcceptedOrder.removeFirst())
        }
    }

    private fun handleFailure(
        record: PendingVoteRecord,
        failure: Exception,
    ) {
        val failureDescription = when (failure) {
            is PermanentVoteFailure -> failure.description
            else -> when {
                failure.findCause<HttpException>() != null -> "HTTP ${failure.findCause<HttpException>()!!.code()}"
                failure.findCause<IOException>() != null -> "network failure"
                failure is ResponseParserError -> "API rejected vote"
                else -> failure.javaClass.simpleName
            }
        }
        if (isPermanent(failure)) {
            pendingVotes.markFailed(record.eventId, failureDescription)
            logger.severe(
                "Permanently failed Votifier vote ${record.eventId} ($failureDescription); " +
                    "${pendingVotes.pendingCount()} pending and ${pendingVotes.failedCount()} failed",
            )
            return
        }

        pendingVotes.recordRetry(record.eventId, pendingVotes.currentTimeMillis(), failureDescription)
        val updated = pendingVotes.get(record.eventId)
        logger.warning(
            "Votifier vote ${record.eventId} delivery failed ($failureDescription); " +
                "retry ${updated?.attempts}, ${pendingVotes.pendingCount()} pending",
        )
    }

    private inline fun <reified T : Throwable> Throwable.findCause(): T? =
        generateSequence(this) { it.cause }.filterIsInstance<T>().firstOrNull()

    private fun isPermanent(failure: Exception): Boolean {
        if (failure is PermanentVoteFailure || failure is ResponseParserError ||
            failure is IllegalArgumentException || failure is IllegalStateException
        ) {
            return true
        }
        val httpException = failure.findCause<HttpException>()
        if (httpException != null) {
            return httpException.code() in 400..499 && httpException.code() != 408 && httpException.code() != 429
        }
        if (failure.findCause<IOException>() != null) return false
        return true
    }

    private class PermanentVoteFailure(val description: String) : Exception()

    private companion object {
        const val RETRY_SCAN_INTERVAL_MILLIS = 1_000L
        const val RECENT_EVENT_ID_LIMIT = 4_096
    }
}

internal class VoteNotAcceptedException : Exception()
