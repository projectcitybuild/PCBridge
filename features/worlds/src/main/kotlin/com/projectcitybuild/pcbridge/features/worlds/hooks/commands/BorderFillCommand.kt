package com.projectcitybuild.pcbridge.features.worlds.hooks.commands

import com.mojang.brigadier.Command
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.worlds.WorldsPermissions
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
import com.projectcitybuild.pcbridge.features.worlds.domain.services.WorldBorderFillService
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import org.bukkit.plugin.Plugin

class BorderFillCommand(
    plugin: Plugin,
    private val fillService: WorldBorderFillService,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    constructor(
        plugin: Plugin,
        worldBorderRepository: WorldBorderRepository,
        taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
    ) : this(
        plugin,
        WorldBorderFillService(worldBorderRepository),
        taskExecutor,
    )

    override val builder = command("fill") {
        description = l10n.worlds.borderFillCommandDescription
        requiresPermission(WorldsPermissions.MANAGE)
        executesSuspending(taskExecutor) { fillService.preview(it.source.requirePlayer()) }
        literal("confirm") {
            executes {
                // The next engine continues a fill, thus a hot reload must not
                // wait for it as for other commands.
                taskExecutor.execute { fillService.confirm(it.source.requirePlayer()) }
                Command.SINGLE_SUCCESS
            }
        }
        literal("status") {
            executesSuspending(taskExecutor) { fillService.status(it.source.requirePlayer()) }
        }
        literal("cancel") {
            executesSuspending(taskExecutor) { fillService.cancel(it.source.requirePlayer()) }
        }
    }
}
