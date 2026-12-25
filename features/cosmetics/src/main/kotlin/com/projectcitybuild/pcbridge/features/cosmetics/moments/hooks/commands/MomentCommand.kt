package com.projectcitybuild.pcbridge.features.cosmetics.moments.hooks.commands

import com.projectcitybuild.pcbridge.features.cosmetics.moments.MomentsPermissions
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission

class MomentCommand(
    private val startCommand: MomentStartCommand,
    private val stopCommand: MomentStopCommand,
) : BrigadierCommand {
    override val builder = command("moment") {
        description = "Starts or stops a moment for all players"
        requiresPermission(MomentsPermissions.MANAGE)
        then(startCommand)
        then(stopCommand)
    }
}
