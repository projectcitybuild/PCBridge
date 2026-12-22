package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerKickEvent
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class KickCommandTest {
    private val target = onlinePlayer("Steve")
    private val bystander = onlinePlayer("Alex")
    private val sender = mock<CommandSender>().also {
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }
    private val server = mock<Server>().also {
        whenever(it.onlinePlayers).thenReturn(listOf(bystander, target))
    }
    private val plugin = mock<JavaPlugin>().also {
        whenever(it.server).thenReturn(server)
    }

    @Test
    fun `kicks only the named player and shows them the reason as plain text`() = runTest {
        val reason = "<red>Griefing</red> at spawn"

        runCommand("kick Steve $reason")

        verify(target).kick(Component.text(reason), PlayerKickEvent.Cause.KICK_COMMAND)
        verify(bystander, never()).kick(any(), any())
        verify(server).broadcast(l10n.moderation.playerWasKickedForReason("Steve", reason))
    }

    @Test
    fun `the reason is optional`() = runTest {
        runCommand("kick Steve")

        verify(target).kick(l10n.moderation.kickedFromServer, PlayerKickEvent.Cause.KICK_COMMAND)
        verify(server).broadcast(l10n.moderation.playerWasKicked("Steve"))
    }

    @Test
    fun `cannot be used without permission`() = runTest {
        whenever(sender.hasPermission(any<String>())).thenReturn(false)

        assertThrows<CommandSyntaxException> { runCommand("kick Steve") }

        verify(target, never()).kick(any(), any())
    }

    private suspend fun runCommand(input: String) = coroutineScope {
        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(sender)
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(KickCommand(plugin, server, CoroutineScopeCommandTaskExecutor(this)).literal())
        dispatcher.execute(input, source)
    }

    private fun onlinePlayer(name: String) = mock<Player>().also { whenever(it.name).thenReturn(name) }
}
