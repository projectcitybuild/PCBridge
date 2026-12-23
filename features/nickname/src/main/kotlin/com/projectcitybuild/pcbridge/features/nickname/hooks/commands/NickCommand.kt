package com.projectcitybuild.pcbridge.features.nickname.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.nickname.NicknamePermissions
import com.projectcitybuild.pcbridge.features.nickname.domain.repositories.NicknameRepository
import com.projectcitybuild.pcbridge.features.nickname.domain.services.NicknameDisplay
import com.projectcitybuild.pcbridge.features.nickname.nicknameTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * `/nick` shows your nickname, `/nick <nickname>` sets it, and `/nick off`
 * removes it. Add a player name to change the nickname of that player.
 */
class NickCommand(
    plugin: Plugin,
    private val server: Server,
    private val nicknames: NicknameRepository,
    private val display: NicknameDisplay,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val nicknameArg = Argument.word("nickname")
    private val playerArg = Argument.onlinePlayer("player", server)

    override val builder = command("nick") {
        description = "Shows or changes your nickname"
        requiresPermission(NicknamePermissions.USE)
        argument(nicknameArg) {
            argument(playerArg) {
                requires { it.sender.hasPermission(NicknamePermissions.OTHERS.node) }
                executesSuspending(taskExecutor, ::change)
            }
            executesSuspending(taskExecutor, ::change)
        }
        executesSuspending(taskExecutor, ::show)
    }

    private suspend fun show(context: PaperCommandContext) = context.runCommandTracedSafely(nicknameTracer) {
        val player = it.source.requirePlayer()
        val nickname = nicknames.fetch(player.uniqueId)

        player.sendMessage(
            if (nickname == null) l10n.nickname.none else l10n.nickname.current(plainText(nickname)),
        )
    }

    private suspend fun change(context: PaperCommandContext) = context.runCommandTracedSafely(nicknameTracer) {
        val sender = it.source.sender
        val other = playerArg.getOptional(it)
        val target = other ?: it.source.requirePlayer()

        // The requirement of the argument does not apply to all ways to run a command
        if (other != null && !sender.hasPermission(NicknamePermissions.OTHERS.node)) {
            sender.sendMessage(l10n.nickname.errorOthersNotAllowed)
            return@runCommandTracedSafely
        }

        val input = nicknameArg.get(it)
        val nickname = input.takeUnless { value -> value.equals(CLEAR_KEYWORD, ignoreCase = true) }

        if (nickname != null) {
            if (!VALID_NICKNAME.matches(nickname)) {
                sender.sendMessage(l10n.nickname.errorInvalid)
                return@runCommandTracedSafely
            }
            if (isUsedByAnother(nickname, target)) {
                sender.sendMessage(l10n.nickname.errorTaken)
                return@runCommandTracedSafely
            }
        }

        nicknames.set(target.uniqueId, nickname)
        display.apply(target, nickname)

        val message = if (nickname == null) {
            l10n.nickname.cleared(target.name)
        } else {
            l10n.nickname.changed(target.name, nickname)
        }
        sender.sendMessage(message)
        if (sender != target) target.sendMessage(message)
    }

    /**
     * Stops a player from taking the name of another online player.
     */
    private fun isUsedByAnother(
        nickname: String,
        target: Player,
    ) = server.onlinePlayers
        .filter { it.uniqueId != target.uniqueId }
        .any {
            it.name.equals(nickname, ignoreCase = true) ||
                PlainTextComponentSerializer.plainText()
                    .serialize(it.displayName())
                    .equals(nickname, ignoreCase = true)
        }

    private fun plainText(nickname: String) = nickname.replace(COLOR_CODE, "")

    private companion object {
        const val CLEAR_KEYWORD = "off"
        val VALID_NICKNAME = Regex("[A-Za-z0-9_]{1,16}")
        val COLOR_CODE = Regex("§.")
    }
}
