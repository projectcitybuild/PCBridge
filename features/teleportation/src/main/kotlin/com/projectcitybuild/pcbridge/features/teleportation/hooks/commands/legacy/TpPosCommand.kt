package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy

import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.withCoordinateArgs
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class TpPosCommand(
    private val plugin: Plugin,
    private val teleportService: TeleportService,
) : BrigadierCommand {
    override val builder = command("tppos") {
        description = "Teleports you to coordinates"
        requiresPermission(TeleportationPermissions.POSITION)
        withCoordinateArgs(plugin) { context, x, y, z, yaw, pitch ->
            context.runCommandTracedSafely(teleportationTracer) {
                teleportService.position(
                    player = context.source.requirePlayer(),
                    x = x,
                    y = y,
                    z = z,
                    yaw = yaw,
                    pitch = pitch,
                )
            }
        }
    }
}
