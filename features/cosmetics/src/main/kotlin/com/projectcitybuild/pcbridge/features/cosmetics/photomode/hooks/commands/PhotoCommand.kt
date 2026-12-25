package com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands

import com.projectcitybuild.pcbridge.features.cosmetics.photomode.PhotoModePermissions
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission

class PhotoCommand(
    private val poseCommand: PhotoPoseCommand,
    private val lookCommand: PhotoLookCommand,
    private val endCommand: PhotoEndCommand,
) : BrigadierCommand {
    override val builder = command("photo") {
        description = "Poses a mannequin of yourself for a photo"
        requiresPermission(PhotoModePermissions.USE)
        then(poseCommand)
        then(lookCommand)
        then(endCommand)
    }
}
