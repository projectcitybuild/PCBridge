package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy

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

class TpAcceptCommand(
    name: String,
    private val plugin: Plugin,
    private val server: Server,
    private val teleportService: TeleportService,
) : BrigadierCommand {
    override val builder = command(name) {
        description = "Accepts a pending teleport request"
        requiresPermission("essentials.tpaccept")
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(teleportationTracer) {
                teleportService.accept(context.source.requirePlayer(), requesterId = null)
            }
        }
        argument(Argument.onlinePlayer("requester", server)) {
            requiresPermission("essentials.tpaccept")
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(teleportationTracer) {
                    teleportService.accept(
                        context.source.requirePlayer(),
                        Argument.onlinePlayer("requester", server).get(context).uniqueId,
                    )
                }
            }
        }
    }
}
