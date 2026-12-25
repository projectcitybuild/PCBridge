package com.projectcitybuild.pcbridge.runtime.permissions

import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import java.util.UUID

interface PermissionsProvider {
    fun getUserRoles(playerUUID: UUID): Set<String>

    fun setUserRoles(
        playerUUID: UUID,
        roleNames: Set<String>,
    )

    /**
     * Replaces the permissions that the player has from purchases. Permissions
     * from other sources do not change. The permissions are not saved, thus set
     * them again after each connection.
     */
    fun setPurchasedPermissions(
        playerUUID: UUID,
        permissions: List<PurchasedPermission>,
    )
}
