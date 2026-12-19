package com.projectcitybuild.pcbridge.features.social.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.social.SocialPermissions
import com.projectcitybuild.pcbridge.features.social.domain.SocialService
import com.projectcitybuild.pcbridge.features.social.socialTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class UnblockCommand(
    private val plugin: Plugin,
    private val socialService: SocialService,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("unblock") {
        description = "Unblocks a player you previously blocked"
        requiresPermission(SocialPermissions.USE)
        argument(Argument.onlinePlayerName("player", plugin.server)) {
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(socialTracer) {
        val player = context.source.requirePlayer()
        val targetName = Argument.onlinePlayerName("player", plugin.server).get(context)

        socialService.unblock(player, targetName)

        player.sendMessage(l10n.social.playerUnblocked(targetName))
    }
}
