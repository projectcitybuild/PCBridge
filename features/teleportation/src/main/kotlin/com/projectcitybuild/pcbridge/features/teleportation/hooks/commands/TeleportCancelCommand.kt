package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.Server
import org.bukkit.plugin.Plugin

class TeleportCancelCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val application: TeleportService,
) : BrigadierCommand {
    override val builder = command("cancel") {
        description = "Cancels a pending teleport request"
        argument(Argument.onlinePlayer("player", server)) {
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(teleportationTracer) {
                    application.cancel(
                        requester = context.source.requirePlayer(),
                        targetId = Argument.onlinePlayer("player", server).get(context).uniqueId,
                    )
                }
            }
        }
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(teleportationTracer) {
                application.cancel(context.source.requirePlayer())
            }
        }
    }
}
