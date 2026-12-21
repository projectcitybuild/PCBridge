package com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail

import com.projectcitybuild.pcbridge.features.mail.hooks.dialogs.SendMailDialog
import com.projectcitybuild.pcbridge.features.mail.mailTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.extensions.onlinePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import net.kyori.adventure.dialog.DialogLike
import org.bukkit.Server
import org.bukkit.plugin.Plugin

/**
 * Opens a dialog to write a mail. The recipient does not need to be online.
 */
class MailSendCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val createDialog: (String?) -> DialogLike = { SendMailDialog.build(recipientName = it) },
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val recipientArgument = Argument.onlinePlayerName("player", server)

    override val builder = command("send") {
        description = "Sends mail to a player, even if they are offline"
        argument(recipientArgument) {
            executesSuspending(taskExecutor, ::execute)
        }
        executesSuspending(taskExecutor, ::execute)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(mailTracer) {
        val player = context.source.requirePlayer()
        val inputName = recipientArgument.getOptional(context)

        // Use the correct capitalization if the recipient is online
        val recipientName = inputName
            ?.let { name -> server.onlinePlayer(name = name)?.name }
            ?: inputName

        player.showDialog(createDialog(recipientName))
    }
}
