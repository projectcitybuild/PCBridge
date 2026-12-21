package com.projectcitybuild.pcbridge.features.mail

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object MailPermissions {
    // Can read their own mail and send mail to other players
    val USE = PermissionNode("pcbridge.mail.use")
}
