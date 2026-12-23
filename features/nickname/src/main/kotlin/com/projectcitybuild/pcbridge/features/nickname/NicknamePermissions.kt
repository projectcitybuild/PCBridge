package com.projectcitybuild.pcbridge.features.nickname

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object NicknamePermissions {
    // Can see, set, and remove their own nickname
    val USE = PermissionNode("pcbridge.nickname")

    // Can set and remove the nickname of another player
    val OTHERS = PermissionNode("pcbridge.nickname.others")
}
