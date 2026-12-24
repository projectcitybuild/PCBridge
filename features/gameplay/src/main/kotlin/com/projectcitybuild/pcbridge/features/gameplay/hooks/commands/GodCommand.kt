package com.projectcitybuild.pcbridge.features.gameplay.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.gameplay.GameplayPermissions
import com.projectcitybuild.pcbridge.features.gameplay.gameplayTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.Server
import org.bukkit.plugin.Plugin

/**
 * The server saves the invulnerable flag with the player, thus god mode stays
 * on after they leave.
 */
class GodCommand(
    plugin: Plugin,
    server: Server,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val playerArg = Argument.onlinePlayer("player", server)

    override val builder = command("god") {
        description = l10n.gameplay.godCommandDescription
        requiresPermission(GameplayPermissions.GOD)
        argument(playerArg) {
            requiresPermission(GameplayPermissions.GOD_OTHERS)
            executesSuspending(taskExecutor, ::execute)
        }
        executesSuspending(taskExecutor, ::execute)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(gameplayTracer) { commandContext ->
        val sender = commandContext.source.sender
        val target = playerArg.getOptional(commandContext) ?: commandContext.source.requirePlayer()

        target.isInvulnerable = !target.isInvulnerable

        val message = if (target.isInvulnerable) {
            l10n.gameplay.playerGodModeEnabled(target.name)
        } else {
            l10n.gameplay.playerGodModeDisabled(target.name)
        }
        sender.sendMessage(message)
        if (target != sender) target.sendMessage(message)
    }
}
