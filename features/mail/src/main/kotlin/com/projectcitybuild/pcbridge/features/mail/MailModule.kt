package com.projectcitybuild.pcbridge.features.mail

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import com.projectcitybuild.pcbridge.features.mail.domain.services.MailDateFormatter
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.MailCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailListCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailReadCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailSendCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.listeners.MailReceivedWebhookListener
import com.projectcitybuild.pcbridge.features.mail.hooks.listeners.SendMailDialogListener
import com.projectcitybuild.pcbridge.features.mail.hooks.listeners.UnreadMailJoinListener
import com.projectcitybuild.pcbridge.features.mail.hooks.webhooks.MailReceivedWebhookRoute
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val mailModule =
    module {
        paperFeature("mail") {
            commands(get<MailCommand>())
            listeners(
                get<SendMailDialogListener>(),
                get<UnreadMailJoinListener>(),
                get<MailReceivedWebhookListener>(),
            )
        }

        single {
            MailRepository(
                mailHttpService = get<PCBHttp>().mail,
                playerLookup = get(),
            )
        }

        factory {
            MailDateFormatter(dateTimeFormatter = get())
        }

        factory {
            MailCommand(
                mailListCommand = MailListCommand(
                    plugin = get(),
                    mailRepository = get(),
                    mailDateFormatter = get(),
                    taskExecutor = get<CommandTaskExecutor>(),
                ),
                mailReadCommand = MailReadCommand(
                    plugin = get(),
                    mailRepository = get(),
                    mailDateFormatter = get(),
                    taskExecutor = get<CommandTaskExecutor>(),
                ),
                mailSendCommand = MailSendCommand(
                    plugin = get(),
                    server = get(),
                    taskExecutor = get<CommandTaskExecutor>(),
                ),
            )
        }

        factory {
            SendMailDialogListener(
                mailRepository = get(),
            )
        }

        factory {
            UnreadMailJoinListener(mailRepository = get())
        } bind MissedJoinAction::class

        factory {
            MailReceivedWebhookListener(server = get())
        }

        singleOf(::MailReceivedWebhookRoute) bind WebhookRoute::class
    }
