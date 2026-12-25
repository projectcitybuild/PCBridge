package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.commands

import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.WardrobePermissions
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.dialogs.WardrobeDialog
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class WardrobeCommand(
    private val plugin: Plugin,
    private val dialog: WardrobeDialog,
) : BrigadierCommand {
    override val builder = command("wardrobe") {
        description = "Changes your cosmetics"
        requiresPermission(WardrobePermissions.USE)
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(cosmeticsTracer) {
                dialog.showHome(it.source.requirePlayer())
            }
        }
    }
}
