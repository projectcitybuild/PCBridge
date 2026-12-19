package com.projectcitybuild.pcbridge.features.social.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.social.SocialPermissions
import com.projectcitybuild.pcbridge.features.social.domain.SocialService
import com.projectcitybuild.pcbridge.features.social.socialTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandBuilder
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * /block add|remove <player>
 * /block list
 */
class BlockCommand(
    private val plugin: Plugin,
    private val socialService: SocialService,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val playerArgument = Argument.onlinePlayerName("player", plugin.server)

    override val builder = command("block") {
        description = "Hides a player's messages from you, and yours from them"
        requiresPermission(SocialPermissions.USE)

        withPlayer("add") { player, name ->
            val blocked = socialService.block(player, name)
            player.sendMessage(l10n.social.playerBlocked(blocked.name))
        }
        withPlayer("remove") { player, name ->
            socialService.unblock(player, name)
            player.sendMessage(l10n.social.playerUnblocked(name))
        }
        literal("list") {
            executesSuspending(taskExecutor) { context -> asPlayer(context) { player -> listBlocks(player) } }
        }
        executesSuspending(taskExecutor) { context -> asPlayer(context) { player -> listBlocks(player) } }
    }

    private suspend fun listBlocks(player: Player) {
        val blocks = socialService.blocks(player)
        player.sendMessage(
            if (blocks.isEmpty()) {
                l10n.social.blockListEmpty
            } else {
                l10n.social.blockList(blocks.map { it.name })
            },
        )
    }

    private fun CommandBuilder.withPlayer(
        name: String,
        action: suspend (player: Player, targetName: String) -> Unit,
    ) = literal(name) {
        argument(playerArgument) {
            executesSuspending(taskExecutor) { context ->
                asPlayer(context) { player -> action(player, playerArgument.get(context)) }
            }
        }
    }

    private suspend fun asPlayer(
        context: PaperCommandContext,
        block: suspend (Player) -> Unit,
    ) = context.runCommandTracedSafely(socialTracer) {
        block(context.source.requirePlayer())
    }
}
