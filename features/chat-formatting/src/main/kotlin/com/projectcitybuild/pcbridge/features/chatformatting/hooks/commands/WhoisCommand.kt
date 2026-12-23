package com.projectcitybuild.pcbridge.features.chatformatting.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.chatformatting.chatFormattingTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * `/whois <nickname>` shows the username of an online player.
 *
 * The nickname comes from the display name of the player, thus it does not
 * matter which plugin set it.
 */
class WhoisCommand(
    plugin: Plugin,
    private val server: Server,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val nicknameArg = Argument.greedyString("nickname")

    override val builder = command("whois") {
        description = "Shows the username of a player with a nickname"
        argument(nicknameArg) {
            suggests { context, suggestions ->
                nicknamedPlayers(context.source.sender)
                    .map { (_, nickname) -> nickname }
                    .filter { it.startsWith(suggestions.remaining, ignoreCase = true) }
                    .sortedWith(String.CASE_INSENSITIVE_ORDER)
                    .forEach(suggestions::suggest)
                suggestions.buildFuture()
            }
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(chatFormattingTracer) {
        val sender = it.source.sender
        val query = nicknameArg.get(it).trim()

        val matches = nicknamedPlayers(sender)
            .filter { (_, nickname) -> nickname.equals(query, ignoreCase = true) }

        if (matches.isEmpty()) {
            sender.sendMessage(l10n.whois.notFound(query))
            return@runCommandTracedSafely
        }
        matches.forEach { (player, nickname) ->
            sender.sendMessage(l10n.whois.realName(nickname = nickname, name = player.name))
        }
    }

    /**
     * The online players that [viewer] can see, and that have a nickname.
     */
    private fun nicknamedPlayers(viewer: CommandSender): List<Pair<Player, String>> = server.onlinePlayers
        .filter { viewer !is Player || viewer.canSee(it) }
        .mapNotNull { player ->
            val nickname = plainNickname(player)
            if (nickname.isBlank() || nickname == player.name) null else player to nickname
        }

    private fun plainNickname(player: Player) = PlainTextComponentSerializer.plainText()
        .serialize(player.displayName())
        .replace(COLOR_CODE, "")
        // Essentials puts this before a nickname
        .removePrefix("~")

    private companion object {
        val COLOR_CODE = Regex("§.")
    }
}
