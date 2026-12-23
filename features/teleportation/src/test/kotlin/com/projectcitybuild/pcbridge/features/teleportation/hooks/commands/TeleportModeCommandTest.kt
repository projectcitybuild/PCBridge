package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.FakeMinecraftDispatcher
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.repositories.TeleportModeRepository
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class TeleportModeCommandTest {
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }
    private val source = mock<CommandSourceStack>().also {
        whenever(it.sender).thenReturn(player)
    }
    private val teleportModes = mock<TeleportModeRepository>()
    private val command = TeleportModeCommand(mock(), teleportModes)
    private val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
        root.addChild(command.literal())
    }

    @BeforeEach
    fun setUp() {
        FakeMinecraftDispatcher.install(Dispatchers.Unconfined)
    }

    @Test
    fun `shows the current mode and the other modes`() {
        whenever(teleportModes.get(player.uniqueId)).thenReturn(TeleportMode.AUTO)

        dispatcher.execute("mode", source)

        verify(player).sendMessage(
            l10n.teleportation.teleportMode(
                mode = "auto",
                description = l10n.teleportation.teleportModeAutoDescription,
            ),
        )
    }

    @Test
    fun `changes the mode`() = runBlocking {
        whenever(teleportModes.set(any(), any())).thenReturn(true)

        dispatcher.execute("mode off", source)

        verify(teleportModes).set(player.uniqueId, TeleportMode.OFF)
        verify(player).sendMessage(
            l10n.teleportation.teleportModeChanged("off", l10n.teleportation.teleportModeOffDescription),
        )
    }

    @Test
    fun `reports a change that was not saved`() = runBlocking {
        whenever(teleportModes.set(player.uniqueId, TeleportMode.AUTO)).thenReturn(false)
        whenever(teleportModes.set(player.uniqueId, TeleportMode.OFF)).thenThrow(RuntimeException("failure"))

        dispatcher.execute("mode auto", source)
        dispatcher.execute("mode off", source)

        verify(player).sendMessage(l10n.teleportation.errorTeleportModeUnavailable)
        verify(player).sendMessage(l10n.errors.commandUnexpectedError)
    }

    @Test
    fun `refuses an unknown mode and needs its permission`() {
        assertThrows(CommandSyntaxException::class.java) { dispatcher.execute("mode sometimes", source) }

        assertTrue(command.literal().canUse(source))
        whenever(player.hasPermission(TeleportationPermissions.MODE.node)).thenReturn(false)
        assertFalse(command.literal().canUse(source))
    }
}
