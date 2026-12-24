package com.projectcitybuild.pcbridge.features.mail.hooks.listeners

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import com.projectcitybuild.pcbridge.features.mail.hooks.dialogs.SendMailDialog
import com.projectcitybuild.pcbridge.features.mail.mailTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.permissions.hasPermission
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.event.player.PlayerCustomClickEvent
import kotlinx.coroutines.CancellationException
import net.kyori.adventure.dialog.DialogLike
import net.kyori.adventure.text.Component
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class SendMailDialogListener(
    private val mailRepository: MailRepository,
    private val createDialog: (String?, String?, String?, Component?) -> DialogLike = SendMailDialog::build,
) : Listener {
    @EventHandler
    suspend fun onPlayerCustomClickEvent(event: PlayerCustomClickEvent) = event.traced(mailTracer, this::class.java) {
        if (!event.identifier.equals(SendMailDialog.submitButtonKey)) {
            return@traced
        }
        val sender = (event.commonConnection as? PlayerGameConnection)?.player
            ?: return@traced

        // The client sends this event, thus a player can send it without the dialog.
        if (!sender.hasPermission(MailPermissions.USE)) {
            sender.sendMessage(l10n.errors.commandErrorNotPermitted)
            return@traced
        }

        val view = event.dialogResponseView
        if (view == null) {
            log.error { "DialogResponseView was null for ${event.identifier}" }
            return@traced
        }

        val recipientName = view.getText(SendMailDialog.RECIPIENT_KEY)?.trim()
        val subject = view.getText(SendMailDialog.SUBJECT_KEY)?.trim()
        val body = view.getText(SendMailDialog.BODY_KEY)?.trim()

        val inputError = when {
            recipientName.isNullOrEmpty() -> l10n.mail.errorRecipientCannotBeEmpty
            subject.isNullOrEmpty() -> l10n.mail.errorSubjectCannotBeEmpty
            body.isNullOrEmpty() -> l10n.mail.errorBodyCannotBeEmpty
            else -> null
        }
        if (inputError != null || recipientName == null || subject == null || body == null) {
            sender.showDialog(createDialog(recipientName, subject, body, inputError))
            return@traced
        }

        try {
            mailRepository.send(
                senderUUID = sender.uniqueId,
                recipientName = recipientName,
                subject = subject,
                body = body,
            )
        } catch (_: MailRepository.SendFailure.RecipientNotFound) {
            sender.sendMessage(l10n.mail.errorRecipientNotFound(recipientName))
            return@traced
        } catch (_: MailRepository.SendFailure.RecipientNeverJoined) {
            sender.sendMessage(l10n.mail.errorRecipientNeverJoined(recipientName))
            return@traced
        } catch (_: MailRepository.SendFailure.SendingTooQuickly) {
            sender.sendMessage(l10n.mail.errorSendingTooQuickly)
            return@traced
        } catch (e: ResponseParserError.Validation) {
            sender.sendMessage(l10n.errors.errorWithMessage(e.message))
            return@traced
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error(e) { "Failed to send mail" }
            sender.sendMessage(l10n.errors.commandUnexpectedError)
            return@traced
        }

        // PCB tells the recipient with a webhook, on whichever server they are online
        sender.sendMessage(l10n.mail.mailSent(recipientName))
    }
}
