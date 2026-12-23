package com.projectcitybuild.pcbridge.features.moderate

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object ModeratePermissions {
    // Can use moderation commands
    val MODERATE = PermissionNode("pcbridge.moderate")

    // Can see when a player was last on the server
    val SEEN = PermissionNode("pcbridge.moderate.seen")
}
