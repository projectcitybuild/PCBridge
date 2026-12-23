package com.projectcitybuild.pcbridge.platform.paper.coroutines

import com.mojang.brigadier.CommandDispatcher
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class WorkInProgressTest {
    private val sender = mock<CommandSender>()
    private val source = mock<CommandSourceStack>().also { whenever(it.sender).thenReturn(sender) }

    private fun TestScope.runCommand(work: suspend () -> Unit) {
        val definition = command("test") {
            executesSuspending(CoroutineScopeCommandTaskExecutor(backgroundScope)) { work() }
        }
        CommandDispatcher<CommandSourceStack>().apply { root.addChild(definition.node) }.execute("test", source)
        runCurrent()
    }

    @Test
    fun `a hot reload waits until a command completes`() = runTest {
        var completed = false
        runCommand {
            delay(300.milliseconds)
            completed = true
        }

        val interrupted = WorkInProgress.awaitCompletion(timeout = 2.seconds)

        assertEquals(0, interrupted)
        assertEquals(true, completed)
        assertEquals(300, currentTime)
        verify(sender, never()).sendMessage(any<Component>())
    }

    @Test
    fun `the sender of a command that does not complete in time is told`() = runTest {
        runCommand { awaitCancellation() }

        val interrupted = WorkInProgress.awaitCompletion(timeout = 2.seconds)

        assertEquals(1, interrupted)
        assertEquals(2_000, currentTime)
        verify(sender).sendMessage(l10n.errors.commandInterrupted)
    }

    @Test
    fun `work that starts later does not make the hot reload longer`() = runTest {
        runCommand {
            delay(300.milliseconds)
            runCommand { delay(1.seconds) }
        }

        WorkInProgress.awaitCompletion(timeout = 2.seconds)

        assertEquals(300, currentTime)
    }
}
