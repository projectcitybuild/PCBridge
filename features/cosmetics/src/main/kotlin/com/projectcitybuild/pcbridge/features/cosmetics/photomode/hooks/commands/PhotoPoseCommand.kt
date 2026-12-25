package com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.PhotoModePermissions
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain.PhotoPose
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain.PhotoPoses
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class PhotoPoseCommand(
    private val plugin: Plugin,
    private val photoPoses: PhotoPoses,
) : BrigadierCommand {
    private val poseArgument = Argument.enumValue("pose", PhotoPose::class.java) { it.name.lowercase() }

    override val builder = command("pose") {
        description = "Puts a mannequin of yourself where you stand"
        requiresPermission(PhotoModePermissions.USE)
        argument(poseArgument) {
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(cosmeticsTracer) {
                    val player = it.source.requirePlayer()
                    val isPosed = photoPoses.pose(player, poseArgument.get(it))
                    player.sendMessage(
                        if (isPosed) l10n.photo.posed(PhotoPoses.DURATION.inWholeMinutes) else l10n.photo.errorNotPossible,
                    )
                }
            }
        }
    }
}
