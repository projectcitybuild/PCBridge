package com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerMailInboxData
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
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import org.bukkit.plugin.Plugin

class MailListCommand(
    private val plugin: Plugin,
    private val mailRepository: MailRepository,
    private val mailDateFormatter: MailDateFormatter,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    companion object {
        const val PAGE_SIZE = 10
    }

    // The PCB API uses cursor pagination. A cursor only contains URL-safe Base64 characters.
    private val cursorArgument = Argument.word("cursor")

    override val builder = command("list") {
        description = "Lists the mail in your inbox"
        argument(cursorArgument) {
            executesSuspending(taskExecutor, ::execute)
        }
        executesSuspending(taskExecutor, ::execute)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(mailTracer) {
        val player = context.source.requirePlayer()
        val cursor = cursorArgument.getOptional(context)

        val inbox =
            mailRepository.inbox(
                playerUUID = player.uniqueId,
                cursor = cursor,
                perPage = PAGE_SIZE,
            )

        if (inbox.data.isEmpty()) {
            player.sendMessage(
                if (cursor == null) {
                    l10n.mail.noMailFound
                } else {
                    l10n.pagination.errorPageNotFound
                },
            )
            return@runCommandTracedSafely
        }

        var message = l10n.mail.inboxTitle.appendNewline()
        inbox.data.forEach { mail ->
            message = message.append(inboxItem(mail)).appendNewline()
        }
        message = message.append(footer(nextCursor = inbox.nextCursor))

        player.sendMessage(message)
    }

    private fun inboxItem(mail: PlayerMailInboxData) = l10n.mail
        .inboxItem(
            subject = MailMiniMessage.parse(mail.subject),
            sender = mail.sender,
            receivedAt = mailDateFormatter.format(mail.receivedAt),
            isUnread = mail.readAt == null,
            isAnnouncement = mail.category == MailCategory.announcement,
            isSystem = mail.category == MailCategory.system,
        ).clickEvent(ClickEvent.runCommand("/mail read ${mail.id}"))
        .hoverEvent(HoverEvent.showText(l10n.mail.inboxItemHover))

    private fun footer(nextCursor: String?): Component {
        if (nextCursor == null) {
            return l10n.mail.inboxFooter
        }
        val nextButton = l10n.pagination.pageNextButton
            .clickEvent(ClickEvent.runCommand("/mail list $nextCursor"))
            .hoverEvent(HoverEvent.showText(l10n.pagination.pageNextButtonHover))

        return l10n.mail.inboxFooter
            .append(Component.space())
            .append(nextButton)
            .append(Component.space())
            .append(l10n.mail.inboxFooter)
    }
}
