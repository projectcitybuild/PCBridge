package com.projectcitybuild.pcbridge.features.maintenance.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.features.maintenance.MaintenancePermissions
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceState
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceToggledEvent
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.maintenanceStateKey
import com.projectcitybuild.pcbridge.features.maintenance.maintenanceTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import org.bukkit.Server
import org.bukkit.plugin.Plugin

class MaintenanceCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val store: Store,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val errorTracker: ErrorTracker,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("maintenance") {
        description = "Enables or disables server maintenance mode"
        requiresPermission(MaintenancePermissions.MANAGE)
        argument(Argument.onOff("enabled")) {
            executesSuspending(taskExecutor, ::toggle)
        }
        executesSuspending(taskExecutor, ::status)
    }

    private suspend fun toggle(context: PaperCommandContext) = context.runCommandTracedSafely(maintenanceTracer) {
        val sender = context.source.sender

        val desiredState = Argument.onOff("enabled").get(context)
        val currentState = store.state(maintenanceStateKey).enabled

        if (currentState == desiredState) {
            sender.sendMessage(l10n.maintenance.maintenanceAlreadyInState(desiredState))
            return@runCommandTracedSafely
        }

        store.mutate(maintenanceStateKey) {
            MaintenanceState(enabled = desiredState)
        }
        // Save immediately. If not, a crash can open the server to all players.
        val saved = errorTracker.catching { store.persist() }

        eventBroadcaster.broadcast(
            MaintenanceToggledEvent(enabled = desiredState),
        )
        server.broadcast(l10n.maintenance.maintenanceModeChanged(desiredState))
        if (saved.isFailure) {
            sender.sendMessage(l10n.maintenance.maintenanceNotSaved)
        }
    }

    private suspend fun status(context: PaperCommandContext) = context.runCommandTracedSafely(maintenanceTracer) {
        val sender = context.source.sender

        val state = store.state(maintenanceStateKey).enabled
        sender.sendMessage(l10n.maintenance.maintenanceStatus(state))
    }
}
