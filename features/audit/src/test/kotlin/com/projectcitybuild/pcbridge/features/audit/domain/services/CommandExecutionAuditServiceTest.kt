package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.observability.logging.Logger
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

class CommandExecutionAuditServiceTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `failed batch is retried with the same event id and removed after delivery`() = runBlocking {
        Logger.configure("command-execution-audit-test")
        val file = File(tempDir.toFile(), "outbox.json")
        val storage = JsonFileStorage<List<CommandExecutionEvent>>(
            object : TypeToken<List<CommandExecutionEvent>>() {},
        )
        val attempts = AtomicInteger()
        val delivered = CompletableDeferred<CommandExecutionEvent>()
        val event = event()
        val service = CommandExecutionAuditService(
            outboxFile = file,
            storage = storage,
            sendBatch = { batch ->
                if (attempts.incrementAndGet() == 1) {
                    throw IOException("temporary outage")
                }
                delivered.complete(batch.events.single())
            },
            retryDelay = 1.milliseconds,
            pollInterval = 1.milliseconds,
        )

        service.record(event)

        assertEquals(event.id, withTimeout(2_000) { delivered.await() }.id)
        service.onShutdown()

        assertEquals(2, attempts.get())
        assertEquals(emptyList<CommandExecutionEvent>(), storage.read(file))
    }

    private fun event() = CommandExecutionEvent(
        id = UUID.randomUUID().toString(),
        playerUUID = null,
        elevationId = null,
        worldUUID = null,
        actorType = "console",
        commandRoot = "list",
        commandInput = "list",
        x = null,
        y = null,
        z = null,
        pitch = null,
        yaw = null,
        wasOp = false,
        outcome = "unknown",
        createdAt = "2026-12-01T00:00:00Z",
    )
}
