package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy

import com.projectcitybuild.pcbridge.features.teleportation.EssentialsTeleportPermissions
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportFlags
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

class TpoCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val teleportService: TeleportService,
) : BrigadierCommand {
    override val builder = command("tpo") {
        description = "Teleports you to a player, bypassing teleport requests"
        requiresPermission(
            EssentialsTeleportPermissions.TPO,
            TeleportationPermissions.REQUEST,
            TeleportationPermissions.FORCE,
        )
        argument(Argument.onlinePlayer("player", server)) {
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(teleportationTracer) {
                    val target = Argument.onlinePlayer("player", server).get(context)
                    teleportService.to(
                        requester = context.source.requirePlayer(),
                        target = target,
                        flags = TeleportFlags(force = true),
                    )
                }
            }
        }
    }
}
