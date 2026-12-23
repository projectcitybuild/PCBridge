package com.projectcitybuild.pcbridge.features.chatformatting.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.whenever

class WhoisCommandTest {
    private val viewer = mock(Player::class.java).also {
        whenever(it.name).thenReturn("viewer")
        whenever(it.displayName()).thenReturn(Component.text("viewer"))
        whenever(it.canSee(it)).thenReturn(true)
    }
    private val nicknamed = player("Steve123", displayName = "~Bob")
    private val hidden = player("Ghost", displayName = "Bobby", visible = false)
    private val server = mock(Server::class.java).also {
        whenever(it.onlinePlayers).thenReturn(listOf(viewer, nicknamed, hidden))
    }
    private val source = mock(CommandSourceStack::class.java).also {
        whenever(it.sender).thenReturn(viewer)
    }

    @Test
    fun `shows the username for a nickname, without permissions`() = runTest {
        dispatcher(this).execute("whois bob", source)
        advanceUntilIdle()

        verify(viewer).sendMessage(l10n.whois.realName(nickname = "Bob", name = "Steve123"))
    }

    @Test
    fun `does not show a player that the sender cannot see`() = runTest {
        dispatcher(this).execute("whois Bobby", source)
        advanceUntilIdle()

        verify(viewer).sendMessage(l10n.whois.notFound("Bobby"))
    }

    @Test
    fun `suggests only the nicknames of visible players`() = runTest {
        val dispatcher = dispatcher(this)

        val suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("whois b", source)).get()

        assertEquals(listOf("Bob"), suggestions.list.map { it.text })
    }

    private fun dispatcher(scope: CoroutineScope) = CommandDispatcher<CommandSourceStack>().apply {
        root.addChild(
            WhoisCommand(
                plugin = mock(Plugin::class.java),
                server = server,
                taskExecutor = CoroutineScopeCommandTaskExecutor(scope),
            ).literal(),
        )
    }

    private fun player(
        name: String,
        displayName: String,
        visible: Boolean = true,
    ) = mock(Player::class.java).also {
        whenever(it.name).thenReturn(name)
        whenever(it.displayName()).thenReturn(Component.text(displayName))
        whenever(viewer.canSee(it)).thenReturn(visible)
    }
}
