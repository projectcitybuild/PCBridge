package com.projectcitybuild.pcbridge.features.moderate

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object ModeratePermissions {
    // Can use moderation commands
    val MODERATE = PermissionNode("pcbridge.moderate")

    // Can see when a player was last on the server
    val SEEN = PermissionNode("pcbridge.moderate.seen")

    // Can mute and unmute players
    val MUTE = PermissionNode("pcbridge.moderate.mute")

    // Can look in the inventory of another player
    val INVENTORY_VIEW = PermissionNode("pcbridge.inventory.view")

    // Can open their own ender chest from anywhere
    val ENDERCHEST = PermissionNode("pcbridge.inventory.enderchest")

    // Can also look in the ender chest of another player
    val ENDERCHEST_OTHERS = PermissionNode("pcbridge.inventory.enderchest.others")

    // Can also move and remove the items in the inventory or ender chest of another player
    val INVENTORY_MODIFY = PermissionNode("pcbridge.inventory.modify")
}
