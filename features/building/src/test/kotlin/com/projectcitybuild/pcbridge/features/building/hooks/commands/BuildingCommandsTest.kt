package com.projectcitybuild.pcbridge.features.building.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.permissions.PermissionNode
import com.projectcitybuild.pcbridge.features.building.BuildingPermissions
import com.projectcitybuild.pcbridge.features.building.domain.data.InvisFrameKey
import com.projectcitybuild.pcbridge.features.building.domain.data.ItemRenamedEvent
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.platform.paper.namespace.SpigotNamespace
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.whenever
import java.util.function.Consumer

@OptIn(ExperimentalCoroutinesApi::class)
class BuildingCommandsTest {
    @Test
    fun `night vision command enables the effect when requested`() =
        runTest {
            val player = mock(Player::class.java)
            val command = NightVisionCommand(mock(Plugin::class.java), CoroutineScopeCommandTaskExecutor(this))
            command.removeNightVision = { }
            var enabled = false
            command.enableNightVision = { enabled = true }

            dispatch(command, "nv on", player, BuildingPermissions.NIGHT_VISION)

            assertTrue(enabled)
            verify(player).sendMessage(l10n.building.nightVisionToggledOn)
        }

    @Test
    fun `night vision command toggles off when already active`() =
        runTest {
            val player = mock(Player::class.java)
            val command = NightVisionCommand(mock(Plugin::class.java), CoroutineScopeCommandTaskExecutor(this))
            command.hasNightVision = { true }
            var enabled = false
            command.removeNightVision = { }
            command.enableNightVision = { enabled = true }

            dispatch(command, "nv", player, BuildingPermissions.NIGHT_VISION)

            assertFalse(enabled)
            verify(player).sendMessage(l10n.building.nightVisionToggledOff)
        }

    @Test
    fun `item name command renames held item and broadcasts rename event`() =
        runTest {
            val player = mock(Player::class.java)
            val item = mock(ItemStack::class.java)
            val meta = mock(ItemMeta::class.java)
            val inventory = mock(PlayerInventory::class.java)
            val broadcaster = mock(SpigotEventBroadcaster::class.java)
            whenever(player.inventory).thenReturn(inventory)
            whenever(inventory.itemInMainHand).thenReturn(item)
            whenever(item.type).thenReturn(Material.STICK)
            whenever(item.itemMeta).thenReturn(meta)

            val command =
                ItemNameCommand(
                    mock(Plugin::class.java),
                    broadcaster,
                    CoroutineScopeCommandTaskExecutor(this),
                )
            dispatch(command, "itemname &aCustom name", player, BuildingPermissions.ITEM_RENAME)

            val name = Component.text("Custom name", NamedTextColor.GREEN)
            verify(meta).displayName(name)
            verify(item).itemMeta = meta
            verify(broadcaster).broadcast(
                argThat { this is ItemRenamedEvent && displayName == name && this.item == item && this.player == player },
            )
        }

    @Test
    fun `item name command does nothing without an item in hand`() = runTest {
        val player = mock(Player::class.java)
        val item = mock(ItemStack::class.java)
        val inventory = mock(PlayerInventory::class.java)
        val broadcaster = mock(SpigotEventBroadcaster::class.java)
        whenever(player.inventory).thenReturn(inventory)
        whenever(inventory.itemInMainHand).thenReturn(item)
        whenever(item.type).thenReturn(Material.AIR)
        val command = ItemNameCommand(mock(Plugin::class.java), broadcaster, CoroutineScopeCommandTaskExecutor(this))

        dispatch(command, "itemname Custom name", player, BuildingPermissions.ITEM_RENAME)

        verify(player).sendMessage(l10n.errors.commandErrorWithPrefix(l10n.building.errorNoItemToRename))
        verifyNoInteractions(broadcaster)
    }

    @Test
    fun `invisible frame command gives a frame that the frame listener recognizes`() = runTest {
        assertGivesMarkedFrame("invisframe", Material.ITEM_FRAME)
        assertGivesMarkedFrame("invisframe glowing", Material.GLOW_ITEM_FRAME)
    }

    private suspend fun TestScope.assertGivesMarkedFrame(
        input: String,
        expectedMaterial: Material,
    ) {
        val player = mock(Player::class.java)
        val inventory = mock(PlayerInventory::class.java)
        whenever(player.inventory).thenReturn(inventory)
        val data = mock(PersistentDataContainer::class.java)
        val frame = mock(ItemStack::class.java)
        doAnswer { invocation ->
            invocation.getArgument<Consumer<PersistentDataContainer>>(0).accept(data)
            true
        }.whenever(frame).editPersistentDataContainer(any())
        val namespace = namespace()
        val command = InvisFrameCommand(mock(Plugin::class.java), namespace, CoroutineScopeCommandTaskExecutor(this))
        command.frameFactory = { material ->
            assertEquals(expectedMaterial, material)
            frame
        }

        dispatch(command, input, player, BuildingPermissions.INVIS_FRAME)

        verify(data).set(namespace.get(InvisFrameKey), PersistentDataType.BOOLEAN, true)
        verify(inventory).addItem(frame)
    }

    private suspend fun TestScope.dispatch(
        command: BrigadierCommand,
        input: String,
        player: Player,
        permission: PermissionNode,
    ) {
        val source = mock(CommandSourceStack::class.java)
        whenever(source.sender).thenReturn(player)
        whenever(player.hasPermission(permission.node)).thenReturn(true)
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())
        dispatcher.execute(input, source)
        runCurrent()
    }

    private fun namespace(): SpigotNamespace {
        val plugin = mock(JavaPlugin::class.java)
        whenever(plugin.namespace()).thenReturn("pcbridge")
        return SpigotNamespace(plugin)
    }
}
