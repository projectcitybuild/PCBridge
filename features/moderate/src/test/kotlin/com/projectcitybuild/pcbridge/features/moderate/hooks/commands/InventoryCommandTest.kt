package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.features.moderate.domain.services.InventoryViews
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class InventoryCommandTest {
    @Test
    fun `cannot be used without permission`() {
        val views = mock<InventoryViews>()
        val command = InventoryCommand(
            plugin = mock<Plugin>(),
            server = mock<Server>(),
            inventoryViews = views,
            taskExecutor = mock(),
        )
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())

        val sender = mock<CommandSender>()
        whenever(sender.hasPermission("pcbridge.inventory.view")).thenReturn(false)
        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(sender)

        assertThrows<CommandSyntaxException> {
            dispatcher.execute("inventory view Steve", source)
        }

        verifyNoInteractions(views)
    }

    @Test
    fun `the ender chest of another player needs its own permission`() {
        val views = mock<InventoryViews>()
        val command = InventoryCommand(
            plugin = mock<Plugin>(),
            server = mock<Server>(),
            inventoryViews = views,
            taskExecutor = mock(),
        )
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())

        val sender = mock<CommandSender>()
        whenever(sender.hasPermission("pcbridge.inventory.enderchest")).thenReturn(true)
        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(sender)

        assertThrows<CommandSyntaxException> {
            dispatcher.execute("inventory enderchest Steve", source)
        }

        verifyNoInteractions(views)
    }
}
