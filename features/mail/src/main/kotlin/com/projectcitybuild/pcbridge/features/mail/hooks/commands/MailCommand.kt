package com.projectcitybuild.pcbridge.features.mail.hooks.commands

import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailListCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailReadCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailSendCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command

class MailCommand(
    private val mailListCommand: MailListCommand,
    private val mailReadCommand: MailReadCommand,
    private val mailSendCommand: MailSendCommand,
) : BrigadierCommand {
    override val builder = command("mail") {
        description = "Lists the mail in your inbox"
        requiresPermission(MailPermissions.USE)
        then(mailListCommand)
        then(mailReadCommand)
        then(mailSendCommand)
        executes(mailListCommand.literal().command)
    }
}
