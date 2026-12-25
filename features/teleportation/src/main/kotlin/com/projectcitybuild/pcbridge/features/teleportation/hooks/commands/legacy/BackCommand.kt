package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy

import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.Server
import org.bukkit.plugin.Plugin

class BackCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val teleportService: TeleportService,
) : BrigadierCommand {
    override val builder = command("back") {
        description = "Returns you to your previous location"
        requiresPermission(TeleportationPermissions.BACK)
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(teleportationTracer) {
                val player = context.source.requirePlayer()
                teleportService.back(player, player)
            }
        }
        argument(Argument.onlinePlayer("player", server)) {
            requiresPermission(TeleportationPermissions.BACK_OTHERS)
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(teleportationTracer) {
                    teleportService.back(
                        operator = context.source.sender,
                        target = Argument.onlinePlayer("player", server).get(context),
                    )
                }
            }
        }
    }
}
