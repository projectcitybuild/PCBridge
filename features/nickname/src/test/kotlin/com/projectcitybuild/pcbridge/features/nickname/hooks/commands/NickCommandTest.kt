package com.projectcitybuild.pcbridge.features.nickname.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.nickname.NicknamePermissions
import com.projectcitybuild.pcbridge.features.nickname.domain.repositories.NicknameRepository
import com.projectcitybuild.pcbridge.features.nickname.domain.services.NicknameDisplay
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class NickCommandTest {
    private val player = player("Notch")
    private val other = player("Jeb")
    private val source = mock<CommandSourceStack>().also {
        whenever(it.sender).thenReturn(player)
        whenever(it.executor).thenReturn(player)
    }
    private val server = mock<Server>().also {
        whenever(it.onlinePlayers).thenReturn(listOf(player, other))
        whenever(it.getPlayer("Jeb")).thenReturn(other)
        whenever(it.getPlayerExact("Jeb")).thenReturn(other)
    }
    private val nicknames = mock<NicknameRepository>()
    private val display = mock<NicknameDisplay>()
    private val command = NickCommand(
        plugin = mock(),
        server = server,
        nicknames = nicknames,
        display = display,
        taskExecutor = CommandTaskExecutor { task -> runBlocking { task() } },
    )
    private val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
        root.addChild(command.literal())
    }

    private fun player(name: String) = mock<Player>().also {
        whenever(it.name).thenReturn(name)
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.displayName()).thenReturn(Component.text(name))
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }

    @Test
    fun `sets your nickname`() = runBlocking<Unit> {
        dispatcher.execute("nick Builder", source)

        verify(nicknames).set(player.uniqueId, "Builder")
        verify(display).apply(player, "Builder")
    }

    @Test
    fun `off removes the nickname`() = runBlocking<Unit> {
        dispatcher.execute("nick off", source)

        verify(nicknames).set(player.uniqueId, null)
        verify(display).apply(player, null)
    }

    @Test
    fun `refuses a name of another player and an invalid name`() = runBlocking<Unit> {
        dispatcher.execute("nick jeb", source)
        dispatcher.execute("nick abcdefghijklmnopq", source)

        verify(player).sendMessage(l10n.nickname.errorTaken)
        verify(player).sendMessage(l10n.nickname.errorInvalid)
        verify(nicknames, never()).set(any(), anyOrNull())
    }

    @Test
    fun `does not show a change that PCB did not save`() = runBlocking<Unit> {
        whenever(nicknames.set(any(), anyOrNull())).thenThrow(RuntimeException("failure"))

        dispatcher.execute("nick Builder", source)

        verify(display, never()).apply(any(), anyOrNull())
        verify(player).sendMessage(l10n.errors.commandUnexpectedError)
    }

    @Test
    fun `needs a permission to change another player`() = runBlocking<Unit> {
        whenever(player.hasPermission(NicknamePermissions.OTHERS.node)).thenReturn(false)

        runCatching { dispatcher.execute("nick Builder Jeb", source) }

        verify(nicknames, never()).set(any(), anyOrNull())
    }

    @Test
    fun `changes the nickname of another player`() = runBlocking<Unit> {
        dispatcher.execute("nick Builder Jeb", source)

        verify(nicknames).set(other.uniqueId, "Builder")
    }

    @Test
    fun `shows the nickname that PCB has`() = runBlocking<Unit> {
        whenever(nicknames.fetch(player.uniqueId)).thenReturn("§aBuilder")

        dispatcher.execute("nick", source)

        verify(player).sendMessage(l10n.nickname.current("Builder"))
    }
}
