package com.projectcitybuild.pcbridge.features.cosmetics.moments.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.moments.MomentsPermissions
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.Moment
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.MomentDirector
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.Server
import org.bukkit.plugin.Plugin

/**
 * `/moment start <moment> [sponsor]`. The announcement thanks the sponsor.
 */
class MomentStartCommand(
    private val plugin: Plugin,
    server: Server,
    private val director: MomentDirector,
) : BrigadierCommand {
    private val momentArgument = Argument.enumValue("moment", Moment::class.java) { it.name.lowercase() }
    private val sponsorArgument = Argument.onlinePlayer("sponsor", server)

    override val builder = command("start") {
        description = "Starts a moment for all players"
        requiresPermission(MomentsPermissions.MANAGE)
        argument(momentArgument) {
            argument(sponsorArgument) {
                executesSuspending(plugin, ::execute)
            }
            executesSuspending(plugin, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(cosmeticsTracer) {
        val sponsor = sponsorArgument.getOptional(it)?.name
        if (!director.start(momentArgument.get(it), sponsor)) {
            it.source.sender.sendMessage(l10n.moments.errorAlreadyRunning)
        }
    }
}
