package com.projectcitybuild.pcbridge.features.mail.hooks.dialogs

import com.projectcitybuild.pcbridge.core.l10n.l10n
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.input.TextDialogInput.MultilineOptions
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

class SendMailDialog {
    companion object {
        const val RECIPIENT_KEY = "recipient"
        const val SUBJECT_KEY = "subject"
        const val BODY_KEY = "body"

        // Same limits as the PCB API validation
        const val SUBJECT_MAX_LENGTH = 191
        const val BODY_MAX_LENGTH = 5000

        val submitButtonKey = Key.key("pcbridge:dialogs/send_mail/submit")

        fun build(
            recipientName: String?,
            subject: String? = null,
            body: String? = null,
            error: Component? = null,
        ) = Dialog.create { builder ->
            builder
                .empty()
                .base(
                    DialogBase
                        .builder(l10n.mail.sendMailDialogTitle)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(error?.let { listOf(errorText(it)) } ?: listOf())
                        .inputs(
                            listOf(
                                recipientInput(initial = recipientName),
                                subjectInput(initial = subject),
                                bodyInput(initial = body),
                            ),
                        ).build(),
                ).type(
                    DialogType.confirmation(
                        sendButton,
                        cancelButton,
                    ),
                )
        }

        private fun errorText(error: Component) = DialogBody.plainMessage(
            error.decorate(TextDecoration.BOLD),
        )

        private fun recipientInput(initial: String?) = DialogInput
            .text(RECIPIENT_KEY, l10n.mail.recipientInputLabel)
            .initial(initial ?: "")
            .maxLength(16)
            .build()

        private fun subjectInput(initial: String?) = DialogInput
            .text(SUBJECT_KEY, l10n.mail.subjectInputLabel)
            .initial(initial ?: "")
            .maxLength(SUBJECT_MAX_LENGTH)
            .build()

        private fun bodyInput(initial: String?) = DialogInput
            .text(BODY_KEY, l10n.mail.bodyInputLabel)
            .initial(initial ?: "")
            .multiline(MultilineOptions.create(null, 120))
            .maxLength(BODY_MAX_LENGTH)
            .build()

        private val sendButton get() =
            ActionButton.create(
                l10n.mail.sendMailButton,
                l10n.mail.sendMailButtonHover,
                100,
                DialogAction.customClick(submitButtonKey, null),
            )

        private val cancelButton get() =
            ActionButton.create(
                l10n.dialogs.dialogCancelButton,
                l10n.dialogs.discardDialogInputHover,
                100,
                null,
            )
    }
}
