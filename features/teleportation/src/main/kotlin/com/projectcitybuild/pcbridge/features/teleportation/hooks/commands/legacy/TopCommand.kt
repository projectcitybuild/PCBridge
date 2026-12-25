package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy

import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class TopCommand(
    private val plugin: Plugin,
    private val teleportService: TeleportService,
) : BrigadierCommand {
    override val builder = command("top") {
        description = "Teleports you to the surface above you"
        requiresPermission(TeleportationPermissions.TOP)
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(teleportationTracer) {
                teleportService.top(context.source.requirePlayer())
            }
        }
    }
}
