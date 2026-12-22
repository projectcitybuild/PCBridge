package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.projectcitybuild.pcbridge.core.filestorage.FileStorage
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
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
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class CommandExecutionAuditService(
    private val outboxFile: File,
    private val storage: FileStorage<List<MinecraftCommandExecutionAuditStoreRequestEventsInner>>,
    private val outbox: ReliableEventOutbox,
    private val retryDelay: Duration = 2.seconds,
) : ShutdownAction {
    private val migrationMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var migrationWorker: Job? = scope.launch { retryLegacyMigration() }

    suspend fun record(event: MinecraftCommandExecutionAuditStoreRequestEventsInner) {
        // The worker migrates the legacy file. A problem with that file must not
        // prevent the audit of new commands.
        outbox.enqueue(event.toOutboxEvent())
    }

    override suspend fun onShutdown(reason: ShutdownReason) {
        val worker = migrationWorker
        migrationWorker = null
        worker?.cancelAndJoin()
    }

    private suspend fun retryLegacyMigration() {
        while (scope.isActive && outboxFile.exists()) {
            try {
                migrateLegacyEvents()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                logSync.error(failure) { "Failed to migrate command execution audit events to the shared outbox" }
                delay(retryDelay)
            }
        }
    }

    private suspend fun migrateLegacyEvents() = migrationMutex.withLock {
        if (!outboxFile.exists()) return@withLock

        val events = try {
            storage.read(outboxFile)
        } catch (failure: JsonParseException) {
            logSync.error(failure) { "The legacy command execution audit file is not valid JSON" }
            null
        }
        if (events == null) {
            moveCorruptFileAside()
            return@withLock
        }
        events.forEach { event -> outbox.enqueue(event.toOutboxEvent()) }
        withContext(Dispatchers.IO) {
            Files.deleteIfExists(outboxFile.toPath())
        }
    }

    /**
     * Keeps the file, so that a person can recover the events. A new migration
     * attempt cannot read it.
     */
    private suspend fun moveCorruptFileAside() = withContext(Dispatchers.IO) {
        val target = outboxFile.resolveSibling("${outboxFile.name}.corrupt")
        Files.move(outboxFile.toPath(), target.toPath())
        logSync.error { "Could not migrate the legacy command execution audit file. Moved it to $target" }
    }

    private fun MinecraftCommandExecutionAuditStoreRequestEventsInner.toOutboxEvent(): OutboxEvent {
        val now = Instant.now()
        return OutboxEvent(
            id = id,
            eventType = EVENT_TYPE,
            payload = Gson().toJson(this),
            payloadVersion = PAYLOAD_VERSION,
            createdAt = now,
            nextAttemptAt = now,
        )
    }

    private companion object {
        const val EVENT_TYPE = "command.execution"
        const val PAYLOAD_VERSION = 1
    }
}
