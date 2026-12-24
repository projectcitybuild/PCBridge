package com.projectcitybuild.pcbridge.features.teleportation

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object TeleportationPermissions {
    // Can teleport to a random location
    val RANDOM = PermissionNode("pcbridge.teleport.random")

    // Can request to teleport to another player
    val REQUEST = PermissionNode("pcbridge.teleport.request")

    // Can bypass teleport requests
    val FORCE = PermissionNode("pcbridge.teleport.force")

    // Can teleport other players
    val OTHERS = PermissionNode("pcbridge.teleport.others")

    // Can teleport all online players
    val ALL = PermissionNode("pcbridge.teleport.all")

    // Can teleport to coordinates
    val POSITION = PermissionNode("pcbridge.teleport.position")

    // Can teleport to the surface above them
    val TOP = PermissionNode("pcbridge.teleport.top")

    // Can teleport to the block that they look at
    val JUMP = PermissionNode("pcbridge.teleport.jump")

    // Can return to the previous location
    val BACK = PermissionNode("pcbridge.teleport.back")

    // Can return another player to their previous location
    val BACK_OTHERS = PermissionNode("pcbridge.teleport.back.others")

    // Can see their teleport history, and go to its locations
    val HISTORY = PermissionNode("pcbridge.teleport.history")

    // Can choose what happens when a player teleports to them
    val MODE = PermissionNode("pcbridge.teleport.mode")

    // Can suppress destination-side teleport notifications
    val SILENT = PermissionNode("pcbridge.teleport.silent")
}
