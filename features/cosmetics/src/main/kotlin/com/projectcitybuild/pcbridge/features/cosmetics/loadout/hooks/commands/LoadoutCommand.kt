package com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.commands

import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.LoadoutPermissions
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs.LoadoutDialog
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class LoadoutCommand(
    private val plugin: Plugin,
    private val dialog: LoadoutDialog,
) : BrigadierCommand {
    override val builder = command("loadout") {
        description = "Changes your cosmetics"
        requiresPermission(LoadoutPermissions.USE)
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(cosmeticsTracer) {
                dialog.showHome(it.source.requirePlayer())
            }
        }
    }
}
