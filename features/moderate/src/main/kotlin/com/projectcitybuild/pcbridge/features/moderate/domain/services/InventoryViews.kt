package com.projectcitybuild.pcbridge.features.moderate.domain.services

import com.projectcitybuild.pcbridge.features.moderate.ModeratePermissions
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import org.bukkit.entity.HumanEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory
import java.util.UUID

/**
 * Keeps the inventories and ender chests of other players that are open.
 *
 * Only the views that this class opens are restricted, thus the inventories of
 * other plugins do not change.
 */
class InventoryViews :
    Listener,
    ShutdownAction {
    private data class View(
        val viewer: Player,
        val targetUuid: UUID,
    )

    private val views = mutableMapOf<UUID, View>()

    fun open(
        viewer: Player,
        target: Player,
        inventory: Inventory = target.inventory,
    ) {
        // Null when another plugin cancels the event
        viewer.openInventory(inventory) ?: return

        // Set after the open, because the open closes the view before it
        views[viewer.uniqueId] = View(viewer, target.uniqueId)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onClick(event: InventoryClickEvent) {
        if (isReadOnly(event.whoClicked)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onDrag(event: InventoryDragEvent) {
        if (isReadOnly(event.whoClicked)) event.isCancelled = true
    }

    @EventHandler
    fun onClose(event: InventoryCloseEvent) {
        views.remove(event.player.uniqueId)
    }

    // The items of a player who left are saved. A change after that would copy or lose items.
    @EventHandler
    fun onQuit(event: PlayerQuitEvent) = close { it.targetUuid == event.player.uniqueId }

    // Nothing keeps a view read-only after the listeners stop, also in a hot reload
    override suspend fun onShutdown(reason: ShutdownReason) = close { true }

    private fun isReadOnly(player: HumanEntity) =
        player.uniqueId in views && !player.hasPermission(ModeratePermissions.INVENTORY_MODIFY.node)

    private fun close(predicate: (View) -> Boolean) {
        // A copy, because each close removes a view
        views.values.filter(predicate).forEach { view ->
            views.remove(view.viewer.uniqueId)
            view.viewer.closeInventory()
        }
    }
}
