package com.projectcitybuild.pcbridge.features.perks.hooks.listeners

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.features.perks.perksTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.tracedSync
import com.projectcitybuild.pcbridge.runtime.permissions.Permissions
import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import java.util.UUID

/**
 * Gives each player the permissions of their perks.
 */
class PurchasedPermissionsListener(
    private val permissions: Permissions,
) : Listener {
    @EventHandler
    fun onPlayerStateCreated(event: PlayerStateCreatedEvent) = event.tracedSync(perksTracer, this::class.java) {
        val purchased = event.state.syncedValue?.purchasedPermissions ?: return@tracedSync
        update(event.playerUUID, purchased)
    }

    @EventHandler
    fun onPlayerStateUpdated(event: PlayerStateUpdatedEvent) = event.tracedSync(perksTracer, this::class.java) {
        val previous = event.prevState?.syncedValue?.purchasedPermissions
        val purchased = event.state.syncedValue?.purchasedPermissions.orEmpty()
        if (previous == purchased) return@tracedSync

        update(event.playerUUID, purchased)
    }

    private fun update(
        playerUUID: UUID,
        purchased: List<PurchasedPermission>,
    ) {
        val (safe, unsafe) = purchased.partition { it.isSafe() }
        if (unsafe.isNotEmpty()) {
            logSync.error { "Refused purchased permissions that are too powerful: ${unsafe.map { it.node }}" }
        }
        permissions.provider.setPurchasedPermissions(playerUUID, safe)
    }

    /**
     * PCB has a list of the permitted nodes. This is a second check, because a
     * wildcard or a group can give a buyer the permissions of staff.
     */
    private fun PurchasedPermission.isSafe() = SINGLE_NODE.matches(node) && !node.startsWith("group.", ignoreCase = true)

    private companion object {
        val SINGLE_NODE = Regex("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)+")
    }
}
