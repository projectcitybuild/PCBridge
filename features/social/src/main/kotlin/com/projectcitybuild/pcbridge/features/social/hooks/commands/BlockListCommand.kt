package com.projectcitybuild.pcbridge.features.social.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.social.SocialPermissions
import com.projectcitybuild.pcbridge.features.social.domain.SocialService
import com.projectcitybuild.pcbridge.features.social.socialTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class BlockListCommand(
    private val plugin: Plugin,
    private val socialService: SocialService,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("blocklist") {
        description = "Lists the players you've blocked"
        requiresPermission(SocialPermissions.USE)
        executesSuspending(taskExecutor, ::execute)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(socialTracer) {
        val player = context.source.requirePlayer()

        val blocks = socialService.blocks(player)

        player.sendMessage(
            if (blocks.isEmpty()) {
                l10n.social.blockListEmpty
            } else {
                l10n.social.blockList(blocks.map { it.name })
            },
        )
    }
}
