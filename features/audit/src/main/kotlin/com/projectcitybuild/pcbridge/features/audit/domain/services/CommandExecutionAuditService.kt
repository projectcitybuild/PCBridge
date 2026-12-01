package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.projectcitybuild.pcbridge.core.filestorage.FileStorage
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionBatchRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionEvent
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.onFailure
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class CommandExecutionAuditService(
    private val outboxFile: File,
    private val storage: FileStorage<List<CommandExecutionEvent>>,
    private val sendBatch: suspend (CommandExecutionBatchRequest) -> Unit,
    private val retryDelay: Duration = 2.seconds,
    private val pollInterval: Duration = 1.seconds,
) : ShutdownAction {
    private val channel = Channel<CommandExecutionEvent>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val stopping = AtomicBoolean()
    private var worker: Job? = null

    @Synchronized
    fun record(event: CommandExecutionEvent) {
        if (worker == null) {
            worker = scope.launch { processOutbox() }
        }

        channel.trySend(event).onFailure { failure ->
            if (failure != null) {
                logSync.error(failure) { "Failed to queue command execution audit event" }
            } else {
                logSync.error { "Failed to queue command execution audit event" }
            }
        }
    }

    override suspend fun onShutdown() {
        stopping.set(true)
        channel.close()
        try {
            worker?.join()
        } finally {
            scope.coroutineContext[Job]?.cancel()
        }
    }

    private suspend fun processOutbox() {
        val pending = readOutbox()
        while (true) {
            val received = withTimeoutOrNull(pollInterval) { channel.receiveCatching() }
            if (received?.isClosed == true) {
                persist(pending)
                return
            }
            received?.getOrNull()?.let(pending::add)

            while (true) {
                val next = channel.tryReceive().getOrNull() ?: break
                pending.add(next)
            }

            if (received != null || pending.isNotEmpty()) {
                persist(pending)
            }

            if (stopping.get()) return
            if (pending.isEmpty()) continue

            val batch = pending.take(MAX_BATCH_SIZE)
            try {
                withTimeout(3.seconds) { sendBatch(CommandExecutionBatchRequest(batch)) }
                repeat(batch.size) { pending.removeAt(0) }
                persist(pending)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                logSync.warn(failure) { "Failed to send command execution audit batch; it will be retried" }
                delay(retryDelay)
            }
        }
    }

    private suspend fun readOutbox(): MutableList<CommandExecutionEvent> {
        while (true) {
            try {
                return storage.read(outboxFile)?.toMutableList() ?: mutableListOf()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                logSync.error(failure) { "Failed to read command execution audit outbox; retrying" }
                delay(retryDelay)
            }
        }
    }

    private suspend fun persist(events: List<CommandExecutionEvent>) {
        while (true) {
            try {
                storage.write(outboxFile, events.toList())
                return
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                logSync.error(failure) { "Failed to persist command execution audit outbox; retrying" }
                delay(retryDelay)
            }
        }
    }

    private companion object {
        const val MAX_BATCH_SIZE = 100
    }
}
