package com.projectcitybuild.pcbridge.features.cosmetics.moments.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.moments.MomentsPermissions
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.MomentDirector
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class MomentStopCommand(
    private val plugin: Plugin,
    private val director: MomentDirector,
) : BrigadierCommand {
    override val builder = command("stop") {
        description = "Stops the moment that is in progress"
        requiresPermission(MomentsPermissions.MANAGE)
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(cosmeticsTracer) {
                it.source.sender.sendMessage(if (director.end()) l10n.moments.stopped else l10n.moments.errorNotRunning)
            }
        }
    }
}
