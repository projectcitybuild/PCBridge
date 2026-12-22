package com.projectcitybuild.pcbridge.features.maintenance.hooks.commands

import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceState
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceToggledEvent
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.maintenanceStateKey
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File

class MaintenanceCommandTest {
    private val sender = mock<CommandSender>().also {
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }
    private val server = mock<Server>()
    private val store = Store(File("unused.json"), JsonFileStorage(object : TypeToken<Map<String, JsonElement>>() {}))
    private val events = mock<SpigotEventBroadcaster>()

    @Test
    fun `reports current maintenance status`() = runTest {
        setMaintenance(true)

        runCommand("maintenance")

        verify(sender).sendMessage(l10n.maintenance.maintenanceStatus(true))
    }

    @Test
    fun `turning maintenance on and off changes the state and tells the server`() = runTest {
        runCommand("maintenance on")

        assertEquals(true, isMaintenanceEnabled())
        verify(events).broadcast(argThat { this is MaintenanceToggledEvent && enabled })
        verify(server).broadcast(l10n.maintenance.maintenanceModeChanged(true))

        runCommand("maintenance off")

        assertEquals(false, isMaintenanceEnabled())
        verify(events).broadcast(argThat { this is MaintenanceToggledEvent && !enabled })
        verify(server).broadcast(l10n.maintenance.maintenanceModeChanged(false))
    }

    @Test
    fun `does not announce a state that is already active`() = runTest {
        setMaintenance(true)

        runCommand("maintenance on")

        verify(sender).sendMessage(l10n.maintenance.maintenanceAlreadyInState(true))
        verify(events, never()).broadcast(any())
        verify(server, never()).broadcast(any<Component>())
    }

    @Test
    fun `cannot be used without permission`() = runTest {
        whenever(sender.hasPermission(any<String>())).thenReturn(false)

        assertThrows<CommandSyntaxException> { runCommand("maintenance on") }

        assertFalse(isMaintenanceEnabled())
    }

    private fun isMaintenanceEnabled() = store.state(maintenanceStateKey).enabled

    private suspend fun setMaintenance(enabled: Boolean) {
        store.mutate(maintenanceStateKey) { MaintenanceState(enabled) }
    }

    /** Returns when the command completes, because it runs in this scope. */
    private suspend fun runCommand(input: String) = coroutineScope {
        val command = MaintenanceCommand(mock(), server, store, events, CoroutineScopeCommandTaskExecutor(this))
        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(sender)
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())
        dispatcher.execute(input, source)
    }
}
