package com.projectcitybuild.pcbridge.features.workstations.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.features.workstations.WorkstationsPermissions
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WorkstationCommandsTest {
    private val plugin = mock<Plugin>()
    private val player = mock<Player>()
    private val source = mock<CommandSourceStack>().also {
        whenever(it.sender).thenReturn(player)
    }
    private val openedMenus = mutableListOf<Pair<String, Player>>()

    @Test
    fun `each command opens its own menu for the invoking player`() = runTest {
        whenever(player.hasPermission(WorkstationsPermissions.USE.node)).thenReturn(true)
        val dispatcher = dispatcher(CoroutineScopeCommandTaskExecutor(this))

        mapOf(
            "anvil" to "anvil",
            "cartographytable" to "cartography",
            "enchanting" to "enchanting",
            "grindstone" to "grindstone",
            "loom" to "loom",
            "smithingtable" to "smithing",
            "stonecutter" to "stonecutter",
            "workbench" to "workbench",
        ).forEach { (input, menu) ->
            openedMenus.clear()

            dispatcher.execute(input, source)
            runCurrent()

            assertEquals(listOf(menu to player), openedMenus)
        }
    }

    @Test
    fun `a player without permission cannot open any workstation`() = runTest {
        val dispatcher = dispatcher(CoroutineScopeCommandTaskExecutor(this))

        dispatcher.root.children.map { it.name }.forEach { input ->
            assertThrows<CommandSyntaxException>(input) { dispatcher.execute(input, source) }
        }
        runCurrent()

        assertEquals(emptyList<Pair<String, Player>>(), openedMenus)
    }

    private fun dispatcher(executor: CommandTaskExecutor): CommandDispatcher<CommandSourceStack> {
        val open: (String, Player) -> Unit = { menu, player -> openedMenus += menu to player }
        val commands = listOf<BrigadierCommand>(
            AnvilCommand(plugin, executor).also { it.menuOpener = open },
            CartographyTableCommand(plugin, executor).also { it.menuOpener = open },
            EnchantingCommand(plugin, executor).also { it.menuOpener = open },
            GrindstoneCommand(plugin, executor).also { it.menuOpener = open },
            LoomCommand(plugin, executor).also { it.menuOpener = open },
            SmithingTableCommand(plugin, executor).also { it.menuOpener = open },
            StoneCutterCommand(plugin, executor).also { it.menuOpener = open },
            WorkbenchCommand(plugin, executor).also { it.menuOpener = open },
        )
        return CommandDispatcher<CommandSourceStack>().also { dispatcher ->
            commands.forEach { dispatcher.root.addChild(it.literal()) }
        }
    }
}
