package com.projectcitybuild.pcbridge.features.warps.hooks.commands.warps

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.warps.WarpsPermissions
import com.projectcitybuild.pcbridge.features.warps.domain.repositories.WarpRepository
import com.projectcitybuild.pcbridge.features.warps.warpsTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.platform.paper.pagination.PageComponentBuilder
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import org.bukkit.plugin.Plugin

class WarpListCommand(
    private val plugin: Plugin,
    private val warpRepository: WarpRepository,
    private val remoteConfig: RemoteConfig,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("list") {
        description = "Lists available warps"
        requiresPermission(WarpsPermissions.TELEPORT)
        argument(Argument.integer("page", min = 1)) {
            executesSuspending(taskExecutor, ::execute)
        }
        executesSuspending(taskExecutor, ::execute)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(warpsTracer) {
        val pageNumber = Argument.integer("page", min = 1).getOptional(context) ?: 1
        val sender = context.source.sender

        val warps =
            warpRepository.all(
                page = pageNumber,
                size = remoteConfig.latest.config.warps.itemsPerPage,
            )
        if (warps.data.isEmpty()) {
            sender.sendMessage(
                if (pageNumber == 1) {
                    l10n.warps.noWarpsFound
                } else {
                    l10n.pagination.errorPageNotFound
                },
            )
            return@runCommandTracedSafely
        }
        val message =
            PageComponentBuilder().buildWithComponents(
                title = l10n.warps.warpsListTitle,
                items = warps.data,
                pageNumber = warps.currentPage,
                totalPages = warps.totalPages,
                pageCommand = { index -> "/warps list $index" },
                itemClickCommand = { "/warp ${it.name}" },
                itemHover = { l10n.lists.teleportTo(it.name) },
                itemDecorator = {
                    l10n.warps.warpListItem(it.name, plugin.server.getWorld(it.worldUuid)?.name ?: it.worldName)
                },
            )
        sender.sendMessage(message)
    }
}
