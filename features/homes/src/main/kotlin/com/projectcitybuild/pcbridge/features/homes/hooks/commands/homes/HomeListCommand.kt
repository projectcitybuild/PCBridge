package com.projectcitybuild.pcbridge.features.homes.hooks.commands.homes

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.homes.domain.repositories.HomeRepository
import com.projectcitybuild.pcbridge.features.homes.homesTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.pagination.PageComponentBuilder
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import org.bukkit.plugin.Plugin

class HomeListCommand(
    private val plugin: Plugin,
    private val homeRepository: HomeRepository,
    private val remoteConfig: RemoteConfig,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("list") {
        description = "Lists your saved homes"
        argument(Argument.integer("page")) {
            executesSuspending(taskExecutor, ::execute)
        }
        executesSuspending(taskExecutor, ::execute)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(homesTracer) {
        val player = context.source.requirePlayer()
        val pageNumber = Argument.integer("page").getOptional(context) ?: 1

        val homes =
            homeRepository.all(
                playerUUID = player.uniqueId,
                page = pageNumber,
                // TODO: make separate entry?
                size = remoteConfig.latest.config.warps.itemsPerPage,
            )

        if (homes.data.isEmpty()) {
            player.sendMessage(
                if (pageNumber == 1) {
                    l10n.homes.noHomesFound
                } else {
                    l10n.pagination.errorPageNotFound
                },
            )
            return@runCommandTracedSafely
        }
        val message =
            PageComponentBuilder().buildWithComponents(
                title = l10n.homes.homesListTitle,
                items = homes.data,
                pageNumber = homes.currentPage,
                totalPages = homes.totalPages,
                pageCommand = { index -> "/homes list $index" },
                itemClickCommand = { "/home ${it.name}" },
                itemHover = { l10n.lists.teleportTo(it.name) },
                itemDecorator = {
                    l10n.homes.homesListItem(
                        it.name,
                        plugin.server.getWorld(it.worldUuid)?.name ?: it.worldName,
                        it.x.toInt(),
                        it.y.toInt(),
                        it.z.toInt(),
                    )
                },
            )
        player.sendMessage(message)
    }
}
