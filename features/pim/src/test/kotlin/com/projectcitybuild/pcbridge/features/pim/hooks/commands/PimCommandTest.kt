package com.projectcitybuild.pcbridge.features.pim.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.permissions.PermissionNode
import com.projectcitybuild.pcbridge.features.pim.PimPermissions
import com.projectcitybuild.pcbridge.features.pim.domain.services.OpElevationService
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.op.OpGrantCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.op.OpRevokeCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.op.OpStatusCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.roles.RolesDebugCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.runtime.permissions.Permissions
import com.projectcitybuild.pcbridge.runtime.permissions.PermissionsProvider
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PimCommandTest {
    private val playerId = UUID.randomUUID()
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
    }
    private val elevationService = mock<OpElevationService>()
    private val permissionsProvider = mock<PermissionsProvider>()

    @Test
    fun `a player without permission cannot use any pim command`() = runTest {
        listOf("pim op grant", "pim op revoke", "pim op status", "pim roles debug admin").forEach {
            assertThrows<CommandSyntaxException>(it) { execute(it) }
        }
        runCurrent()

        verifyNoInteractions(elevationService, permissionsProvider)
    }

    @Test
    fun `a player with only the op permission cannot change their roles`() = runTest {
        allow(PimPermissions.OP)

        assertThrows<CommandSyntaxException> { execute("pim roles debug admin") }
        runCurrent()
        verifyNoInteractions(permissionsProvider)

        execute("pim op revoke")
        runCurrent()
        verify(elevationService).revoke(playerId)
    }

    private fun allow(permission: PermissionNode) {
        whenever(player.hasPermission(permission.node)).thenReturn(true)
    }

    private fun CoroutineScope.execute(input: String) {
        val executor = CoroutineScopeCommandTaskExecutor(this)
        val plugin = mock<Plugin>()
        val command = PimCommand(
            OpGrantCommand(plugin, elevationService, mock(), executor),
            OpRevokeCommand(plugin, elevationService, executor),
            OpStatusCommand(plugin, elevationService, mock(), executor),
            RolesDebugCommand(plugin, Permissions().apply { setProvider(permissionsProvider) }, executor),
        )
        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(player)
        CommandDispatcher<CommandSourceStack>()
            .also { it.root.addChild(command.literal()) }
            .execute(input, source)
    }
}
