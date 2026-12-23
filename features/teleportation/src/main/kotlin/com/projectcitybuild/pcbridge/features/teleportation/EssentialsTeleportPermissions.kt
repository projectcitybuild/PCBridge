package com.projectcitybuild.pcbridge.features.teleportation

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

/**
 * The Essentials permissions that the legacy commands need in addition to
 * [TeleportationPermissions].
 */
object EssentialsTeleportPermissions {
    val TPA = PermissionNode("essentials.tpa")
    val TPA_HERE = PermissionNode("essentials.tpahere")
    val TPO = PermissionNode("essentials.tpo")
    val TPO_HERE = PermissionNode("essentials.tpohere")
    val TP_HERE = PermissionNode("essentials.tphere")
}
