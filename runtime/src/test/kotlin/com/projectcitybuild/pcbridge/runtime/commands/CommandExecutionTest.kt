package com.projectcitybuild.pcbridge.runtime.commands

import com.projectcitybuild.pcbridge.core.l10n.LocalizedComponentException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

class CommandExecutionTest {
    private val sender = mock<CommandSender>()

    @Test
    fun `expected failure tells the sender the reason`() = runTest {
        runCommandSafely(sender) { throw IllegalStateException("You already have a home") }

        assertTrue("You already have a home" in response())
    }

    @Test
    fun `localized failure tells the sender the localized reason`() = runTest {
        runCommandSafely(sender) {
            throw LocalizedComponentException(Component.text("No warp ").append(Component.text("spawn")))
        }

        assertTrue("No warp spawn" in response())
    }

    @Test
    fun `unexpected failure tells the sender about an error but not its details`() = runTest {
        runCommandSafely(sender) { throw IllegalArgumentException("internal details") }

        val response = response()
        assertTrue(response.isNotBlank())
        assertFalse("internal details" in response)
    }

    @Test
    fun `cancellation continues to the caller without a response`() = runTest {
        val cancellation = CancellationException("cancelled")

        val thrown = runCatching {
            runCommandSafely(sender) { throw cancellation }
        }.exceptionOrNull()

        assertSame(cancellation, thrown)
        verify(sender, never()).sendMessage(any<Component>())
    }

    @Test
    fun `synchronous expected failure tells the sender the reason`() {
        runCommandSafelySync(sender) { throw IllegalStateException("You already have a home") }

        assertTrue("You already have a home" in response())
    }

    @Test
    fun `synchronous cancellation continues to the caller without a response`() {
        val cancellation = CancellationException("cancelled")

        val thrown = assertThrows<CancellationException> {
            runCommandSafelySync(sender) { throw cancellation }
        }

        assertSame(cancellation, thrown)
        verify(sender, never()).sendMessage(any<Component>())
    }

    private fun response(): String {
        val message = argumentCaptor<Component>()
        verify(sender).sendMessage(message.capture())
        return PlainTextComponentSerializer.plainText().serialize(message.firstValue)
    }
}
