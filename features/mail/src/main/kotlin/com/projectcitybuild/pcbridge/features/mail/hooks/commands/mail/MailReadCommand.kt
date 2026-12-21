package com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail

import com.projectcitybuild.pcbridge.core.l10n.checkNotNullLocalized
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import com.projectcitybuild.pcbridge.features.mail.domain.services.MailDateFormatter
import com.projectcitybuild.pcbridge.features.mail.domain.services.MailMiniMessage
import com.projectcitybuild.pcbridge.features.mail.mailTracer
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

class MailReadCommand(
    private val plugin: Plugin,
    private val mailRepository: MailRepository,
    private val mailDateFormatter: MailDateFormatter,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val idArgument = Argument.integer("id", min = 1)

    override val builder = command("read") {
        description = "Reads a mail and sets it as read"
        argument(idArgument) {
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(mailTracer) {
        val player = context.source.requirePlayer()
        val mailId = idArgument.get(context)

        val mail = mailRepository.read(player.uniqueId, mailId)
        checkNotNullLocalized(mail) { l10n.mail.errorMailNotFound }

        player.sendMessage(
            l10n.mail.mailContent(
                subject = MailMiniMessage.parse(mail.subject),
                sender = mail.sender,
                receivedAt = mailDateFormatter.format(mail.receivedAt),
                body = MailMiniMessage.parse(mail.body),
            ),
        )
    }
}
