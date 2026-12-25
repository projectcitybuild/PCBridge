package com.projectcitybuild.pcbridge.runtime.permissions

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import java.util.UUID

class BasicPermissionsProvider : PermissionsProvider {
    override fun getUserRoles(playerUUID: UUID): Set<String> {
        logSync.warn { "BasicPermissionsProvider does not support user roles" }
        return emptySet()
    }

    override fun setUserRoles(
        playerUUID: UUID,
        roleNames: Set<String>,
    ) {
        logSync.warn { "BasicPermissionsProvider does not support user roles" }
    }

    override fun setPurchasedPermissions(
        playerUUID: UUID,
        permissions: List<PurchasedPermission>,
    ) {
        logSync.warn { "BasicPermissionsProvider does not support purchased permissions" }
    }
}
