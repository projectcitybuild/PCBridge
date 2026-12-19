package com.projectcitybuild.pcbridge.features.social.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequestOutcome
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
 * /friend add|remove|accept|decline <player>
 * /friend list
 * /friend requests
 */
class FriendCommand(
    private val plugin: Plugin,
    private val socialService: SocialService,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val playerArgument = Argument.onlinePlayerName("player", plugin.server)

    override val builder = command("friend") {
        description = "Manage your friends"
        requiresPermission(SocialPermissions.USE)

        withPlayer("add") { player, name ->
            when (socialService.sendFriendRequest(player, name)) {
                FriendRequestOutcome.SENT -> player.sendMessage(l10n.social.friendRequestSent(name))
                FriendRequestOutcome.ACCEPTED -> player.sendMessage(l10n.social.friendAdded(name))
            }
        }
        withPlayer("remove") { player, name ->
            socialService.removeFriend(player, name)
            player.sendMessage(l10n.social.friendRemoved(name))
        }
        withPlayer("accept") { player, name ->
            socialService.acceptFriendRequest(player, name)
            player.sendMessage(l10n.social.friendAdded(name))
        }
        withPlayer("decline") { player, name ->
            socialService.declineFriendRequest(player, name)
            player.sendMessage(l10n.social.friendRequestDeclined(name))
        }
        literal("list") {
            executesSuspending(taskExecutor) { context -> asPlayer(context) { player -> listFriends(player) } }
        }
        literal("requests") {
            executesSuspending(taskExecutor) { context -> asPlayer(context) { player -> listRequests(player) } }
        }
        executesSuspending(taskExecutor) { context -> asPlayer(context) { player -> listFriends(player) } }
    }

    private suspend fun listFriends(player: Player) {
        val friends = socialService.friends(player)
        player.sendMessage(
            if (friends.isEmpty()) {
                l10n.social.friendListEmpty
            } else {
                // Online friends first
                l10n.social.friendList(
                    friends
                        .map { it.name to socialService.isOnline(it) }
                        .sortedByDescending { (_, online) -> online },
                )
            },
        )
    }

    private suspend fun listRequests(player: Player) {
        val requests = socialService.friendRequests(player)
        if (requests.incoming.isEmpty() && requests.outgoing.isEmpty()) {
            player.sendMessage(l10n.social.friendRequestsEmpty)
            return
        }
        requests.incoming.forEach {
            player.sendMessage(l10n.social.incomingFriendRequest(it.name))
        }
        if (requests.outgoing.isNotEmpty()) {
            player.sendMessage(l10n.social.outgoingFriendRequests(requests.outgoing.map { it.name }))
        }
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
