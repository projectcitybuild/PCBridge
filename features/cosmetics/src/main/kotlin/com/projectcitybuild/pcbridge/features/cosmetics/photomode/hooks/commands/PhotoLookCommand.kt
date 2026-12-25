package com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.PhotoModePermissions
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain.PhotoPoses
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class PhotoLookCommand(
    private val plugin: Plugin,
    private val photoPoses: PhotoPoses,
) : BrigadierCommand {
    override val builder = command("look") {
        description = "Turns your mannequin to you"
        requiresPermission(PhotoModePermissions.USE)
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(cosmeticsTracer) {
                val player = it.source.requirePlayer()
                if (!photoPoses.lookAt(player)) player.sendMessage(l10n.photo.errorNoPose)
            }
        }
    }
}
