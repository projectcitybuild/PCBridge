package com.projectcitybuild.pcbridge.features.outbox.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxStatus
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class OutboxCommandTest {
    private val sender = mock<CommandSender>()
    private val source = mock<CommandSourceStack>()
    private val outbox = mock<ReliableEventOutbox>()
    private val failed = linkedMapOf<UUID, OutboxEvent>()
    private val replayed = mutableListOf<UUID>()

    @BeforeEach
    fun setUp() = runBlocking<Unit> {
        whenever(source.sender).thenReturn(sender)
        whenever(sender.hasPermission("pcbridge.outbox.manage")).thenReturn(true)
        whenever(outbox.listFailed(any())).thenAnswer { failed.values.take(it.getArgument(0)) }
        whenever(outbox.deleteFailed(any())).thenAnswer { failed.remove(it.getArgument<UUID>(0)) != null }
        whenever(outbox.replayFailed(any())).thenAnswer {
            val id = it.getArgument<UUID>(0)
            (failed.remove(id) != null).also { found -> if (found) replayed += id }
        }
    }

    @Test
    fun `sender without permission cannot retry or clear events`() = runTest {
        whenever(sender.hasPermission("pcbridge.outbox.manage")).thenReturn(false)
        val events = addFailedEvents(1)

        listOf("outbox list", "outbox retry all", "outbox clear all").forEach { command ->
            assertThrows<CommandSyntaxException> { run(command) }
        }
        assertEquals(events, failed.keys.toList())
    }

    @Test
    fun `list shows the ID and error of a failed event`() = runTest {
        val event = addFailedEvents(1).single()

        run("outbox list")

        val text = sentText()
        assertTrue(text.contains(event.toString()), text)
        assertTrue(text.contains("HTTP 422"), text)
    }

    @Test
    fun `retry and clear change only the selected event`() = runTest {
        val (retry, clear, keep) = addFailedEvents(3)

        run("outbox retry $retry")
        run("outbox clear $clear")

        assertEquals(listOf(retry), replayed)
        assertEquals(listOf(keep), failed.keys.toList())
    }

    @Test
    fun `retry all and clear all process more events than one batch`() = runTest {
        val events = addFailedEvents(250)
        run("outbox retry all")
        assertEquals(events, replayed)

        addFailedEvents(250)
        run("outbox clear all")
        assertTrue(failed.isEmpty())
        assertEquals(events, replayed)
    }

    @Test
    fun `invalid and unknown event IDs change nothing and are reported`() = runTest {
        val events = addFailedEvents(1)

        listOf("invalid", UUID.randomUUID()).forEach { target ->
            run("outbox retry $target")
            run("outbox clear $target")
        }

        assertEquals(events, failed.keys.toList())
        verify(sender, times(4)).sendMessage(any<Component>())
    }

    private fun addFailedEvents(count: Int): List<UUID> = List(count) {
        val event = OutboxEvent(
            id = UUID.randomUUID(),
            eventType = "test.event",
            payload = "{}",
            payloadVersion = 1,
            createdAt = Instant.EPOCH,
            status = OutboxStatus.FAILED,
            lastError = "HTTP 422",
        )
        failed[event.id] = event
        event.id
    }

    private fun TestScope.run(command: String) {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(
            OutboxCommand(mock(), outbox, CoroutineScopeCommandTaskExecutor(this)).literal(),
        )
        dispatcher.execute(command, source)
        advanceUntilIdle()
    }

    private fun sentText(): String {
        val messages = argumentCaptor<Component>()
        verify(sender, atLeastOnce()).sendMessage(messages.capture())
        return messages.allValues.joinToString("\n") { PlainTextComponentSerializer.plainText().serialize(it) }
    }
}
