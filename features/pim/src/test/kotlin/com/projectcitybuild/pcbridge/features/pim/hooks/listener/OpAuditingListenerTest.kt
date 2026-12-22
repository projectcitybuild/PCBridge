package com.projectcitybuild.pcbridge.features.pim.hooks.listener

import com.projectcitybuild.pcbridge.features.pim.domain.repositories.OpAuditRepository
import kotlinx.coroutines.test.runTest
import org.bukkit.command.CommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.command.RemoteConsoleCommandSender
import org.bukkit.event.server.ServerCommandEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.kotlin.whenever

class OpAuditingListenerTest {
    private val repository = mock(OpAuditRepository::class.java)
    private val listener = OpAuditingListener(repository)

    @Test
    fun `audits op and deop commands with their arguments and sender`() = runTest {
        val console = mock(ConsoleCommandSender::class.java)
        val rcon = mock(RemoteConsoleCommandSender::class.java)

        listener.onServerCommandEvent(command("/OP PlayerOne", console))
        listener.onServerCommandEvent(command("deop PlayerOne", rcon))

        verify(repository).auditCommand("op playerone", OpAuditRepository.Actor.Console)
        verify(repository).auditCommand("deop playerone", OpAuditRepository.Actor.Rcon)
    }

    @Test
    fun `audits op and deop commands that have a namespace`() = runTest {
        val console = mock(ConsoleCommandSender::class.java)

        listOf("minecraft:op playerone", "minecraft:deop playerone", "bukkit:op playerone").forEach {
            listener.onServerCommandEvent(command("/$it", console))

            verify(repository).auditCommand(it, OpAuditRepository.Actor.Console)
        }
    }

    @Test
    fun `ignores unrelated or incomplete commands`() = runTest {
        val console = mock(ConsoleCommandSender::class.java)

        listOf("op", "minecraft:op", "say hello", "say minecraft:op steve", "open door").forEach {
            listener.onServerCommandEvent(command(it, console))
        }

        verifyNoInteractions(repository)
    }

    private fun command(
        command: String,
        sender: CommandSender,
    ) = mock(ServerCommandEvent::class.java).also {
        whenever(it.command).thenReturn(command)
        whenever(it.sender).thenReturn(sender)
    }
}
