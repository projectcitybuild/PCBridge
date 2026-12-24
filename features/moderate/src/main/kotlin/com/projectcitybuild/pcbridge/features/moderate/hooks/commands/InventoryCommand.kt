package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.moderate.ModeratePermissions
import com.projectcitybuild.pcbridge.features.moderate.domain.services.InventoryViews
import com.projectcitybuild.pcbridge.features.moderate.moderateTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.Server
import org.bukkit.plugin.Plugin

class InventoryCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val inventoryViews: InventoryViews,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("inventory") {
        description = "Opens inventories and ender chests"
        // Each subcommand has its own permission
        brigadier {
            requires {
                it.sender.hasPermission(ModeratePermissions.INVENTORY_VIEW.node) ||
                    it.sender.hasPermission(ModeratePermissions.ENDERCHEST.node)
            }
        }
        literal("view") {
            requiresPermission(ModeratePermissions.INVENTORY_VIEW)
            argument(Argument.onlinePlayer("player", server)) {
                executesSuspending(taskExecutor, ::view)
            }
        }
        literal("enderchest") {
            requiresPermission(ModeratePermissions.ENDERCHEST)
            executesSuspending(taskExecutor, ::openOwnEnderChest)
            argument(Argument.onlinePlayer("player", server)) {
                requires { it.sender.hasPermission(ModeratePermissions.ENDERCHEST_OTHERS.node) }
                executesSuspending(taskExecutor, ::openEnderChest)
            }
        }
    }

    private suspend fun view(context: PaperCommandContext) = context.runCommandTracedSafely(moderateTracer) {
        val viewer = context.source.requirePlayer()
        val target = Argument.onlinePlayer("player", server).get(context)

        if (target.uniqueId == viewer.uniqueId) {
            viewer.sendMessage(l10n.moderation.errorOwnInventory)
            return@runCommandTracedSafely
        }
        inventoryViews.open(viewer, target)
    }

    private suspend fun openOwnEnderChest(context: PaperCommandContext) = context.runCommandTracedSafely(moderateTracer) {
        val viewer = context.source.requirePlayer()
        viewer.openInventory(viewer.enderChest)
    }

    private suspend fun openEnderChest(context: PaperCommandContext) = context.runCommandTracedSafely(moderateTracer) {
        val viewer = context.source.requirePlayer()
        val target = Argument.onlinePlayer("player", server).get(context)

        // Their own ender chest is not restricted
        if (target.uniqueId == viewer.uniqueId) {
            viewer.openInventory(viewer.enderChest)
            return@runCommandTracedSafely
        }
        inventoryViews.open(viewer, target, target.enderChest)
    }
}
