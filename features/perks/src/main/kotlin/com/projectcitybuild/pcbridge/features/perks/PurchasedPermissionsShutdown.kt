package com.projectcitybuild.pcbridge.features.perks

import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.permissions.Permissions
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore

/**
 * Removes the purchased permissions before a hot reload. The next engine cannot
 * find the permissions that this engine set, thus it could not remove them after
 * a refund. The next engine sets them again when it continues the sessions.
 */
class PurchasedPermissionsShutdown(
    private val session: SessionStore,
    private val permissions: Permissions,
) : ShutdownAction {
    override suspend fun onShutdown(reason: ShutdownReason) {
        if (reason != ShutdownReason.ENGINE_SWAP) return

        session.state.players
            .filterValues { it.syncedValue?.purchasedPermissions.orEmpty().isNotEmpty() }
            .keys
            .forEach { permissions.provider.setPurchasedPermissions(it, emptyList()) }
    }
}
