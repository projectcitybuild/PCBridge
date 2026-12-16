package com.projectcitybuild.pcbridge.features.outbox

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object OutboxPermissions {
    // Can view, retry and clear failed outbox events
    val MANAGE = PermissionNode("pcbridge.outbox.manage")
}
