package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandActorType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandExecutionOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CommandExecutionAuditServiceTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `record persists command event in the shared outbox`() = runTest {
        val outbox = mock<ReliableEventOutbox>()
        val file = tempDir.resolve("empty-outbox.json").toFile()
        val service = service(file, outbox)
        val commandEvent = event()

        service.record(commandEvent)
        service.onShutdown(ShutdownReason.SERVER_STOP)

        val captured = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(captured.capture())
        assertEquals(commandEvent.id, captured.firstValue.id)
        assertEquals("command.execution", captured.firstValue.eventType)
        assertEquals(
            commandEvent.id.toString(),
            com.google.gson.JsonParser
                .parseString(captured.firstValue.payload)
                .asJsonObject
                .get("id")
                .asString,
        )
    }

    @Test
    fun `legacy audit events migrate before the old file is removed`() = runBlocking<Unit> {
        val outbox = mock<ReliableEventOutbox>()
        val file = tempDir.resolve("legacy-outbox.json").toFile()
        val storage = storage()
        val commandEvent = event()
        storage.write(file, listOf(commandEvent))
        val service = service(file, outbox)

        // The migration uses Dispatchers.IO. Thus, this test must use real time.
        withTimeout(5.seconds) {
            while (file.exists()) delay(1.milliseconds)
        }
        service.onShutdown(ShutdownReason.SERVER_STOP)

        val captured = argumentCaptor<OutboxEvent>()
        verify(outbox).enqueue(captured.capture())
        assertEquals(commandEvent.id, captured.firstValue.id)
        assertFalse(file.exists())
    }

    @Test
    fun `legacy audit events are kept when the outbox cannot store them`() = runBlocking<Unit> {
        val file = tempDir.resolve("retained-outbox.json").toFile()
        val commandEvent = event()
        storage().write(file, listOf(commandEvent))
        val attempted = CompletableDeferred<Unit>()
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.enqueue(any())).thenAnswer {
            attempted.complete(Unit)
            throw IllegalStateException("database is locked")
        }
        val service = service(file, outbox)

        withTimeout(5.seconds) { attempted.await() }
        service.onShutdown(ShutdownReason.SERVER_STOP)

        assertEquals(listOf(commandEvent), storage().read(file))
    }

    @Test
    fun `new events are stored when the legacy file cannot be migrated`() = runBlocking<Unit> {
        val file = tempDir.resolve("blocked-outbox.json").toFile()
        val legacy = event()
        val new = event()
        storage().write(file, listOf(legacy))
        val stored = CopyOnWriteArrayList<UUID>()
        val outbox = mock<ReliableEventOutbox>()
        whenever(outbox.enqueue(any())).thenAnswer {
            val id = it.getArgument<OutboxEvent>(0).id
            check(id != legacy.id) { "The legacy event is not accepted" }
            stored += id
            Unit
        }
        val service = service(file, outbox)

        service.record(new)
        service.onShutdown(ShutdownReason.SERVER_STOP)

        assertEquals(listOf(new.id), stored)
    }

    @Test
    fun `corrupt legacy file is moved aside and kept`() = runBlocking<Unit> {
        listOf("{not json", "").forEachIndexed { index, content ->
            val file = tempDir.resolve("corrupt-$index.json").toFile()
            file.writeText(content)
            val service = service(file, mock<ReliableEventOutbox>())

            withTimeout(5.seconds) {
                while (file.exists()) delay(1.milliseconds)
            }
            service.onShutdown(ShutdownReason.SERVER_STOP)

            assertEquals(content, tempDir.resolve("corrupt-$index.json.corrupt").toFile().readText())
        }
    }

    private fun service(
        file: File,
        outbox: ReliableEventOutbox,
    ) = CommandExecutionAuditService(
        outboxFile = file,
        storage = storage(),
        outbox = outbox,
        retryDelay = kotlin.time.Duration.parse("1ms"),
    )

    private fun storage() = JsonFileStorage<List<MinecraftCommandExecutionAuditStoreRequestEventsInner>>(
        object : TypeToken<List<MinecraftCommandExecutionAuditStoreRequestEventsInner>>() {},
    )

    private fun event() = MinecraftCommandExecutionAuditStoreRequestEventsInner(
        id = UUID.randomUUID(),
        playerUuid = null,
        elevationId = null,
        worldUuid = null,
        actorType = CommandActorType.console,
        commandRoot = "list",
        commandInput = "list",
        x = null,
        y = null,
        z = null,
        pitch = null,
        yaw = null,
        wasOp = false,
        outcome = CommandExecutionOutcome.unknown,
        createdAt = "2026-12-01T00:00:00Z",
    )
}
