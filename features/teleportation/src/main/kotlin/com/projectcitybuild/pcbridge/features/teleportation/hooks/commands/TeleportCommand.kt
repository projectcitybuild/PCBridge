package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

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

class TeleportCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val application: TeleportService,
    private val to: TeleportToCommand,
    private val here: TeleportHereCommand,
    private val send: TeleportSendCommand,
    private val all: TeleportAllCommand,
    private val position: TeleportPosCommand,
    private val random: TeleportRandomCommand,
    private val back: TeleportBackCommand,
    private val history: TeleportHistoryCommand,
    private val accept: TeleportAcceptCommand,
    private val deny: TeleportDenyCommand,
    private val cancel: TeleportCancelCommand,
    private val mode: TeleportModeCommand,
) : BrigadierCommand {
    override val builder = command("tp") {
        description = "Teleports a player to a target"
        argument(Argument.onlinePlayer("player", server)) {
            requiresPermission(TeleportationPermissions.REQUEST)
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(teleportationTracer) {
                    application.to(
                        requester = context.source.requirePlayer(),
                        target = Argument.onlinePlayer("player", server).get(context),
                    )
                }
            }
        }
        then(to)
        then(here)
        then(send)
        then(all)
        then(position)
        then(random)
        then(back)
        then(history)
        then(accept)
        then(deny)
        then(cancel)
        then(mode)
    }
}
