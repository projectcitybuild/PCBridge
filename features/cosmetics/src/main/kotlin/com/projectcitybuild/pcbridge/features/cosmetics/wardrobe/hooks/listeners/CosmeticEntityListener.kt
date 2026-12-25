package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.entities.isCosmetic
import org.bukkit.entity.Entity
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityDropItemEvent
import org.bukkit.event.entity.EntityMountEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.EntityPortalEvent
import org.bukkit.event.entity.EntityTargetEvent
import org.bukkit.event.entity.EntityTransformEvent
import org.bukkit.event.entity.PlayerLeashEntityEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.vehicle.VehicleEnterEvent

/**
 * Makes sure that the entities of cosmetics have no effect on the game. A player
 * must not get items from them, and they must not cause damage.
 *
 * Each handler is fast for other entities, because these events are frequent.
 */
class CosmeticEntityListener : Listener {
    // A player in creative mode can damage an invulnerable entity.
    @EventHandler(priority = EventPriority.LOWEST)
    fun onDamage(event: EntityDamageEvent) {
        val damager = (event as? EntityDamageByEntityEvent)?.damager
        event.cancelFor(event.entity, damager)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInteract(event: PlayerInteractEntityEvent) = event.cancelFor(event.rightClicked)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onInteractAt(event: PlayerInteractAtEntityEvent) = event.cancelFor(event.rightClicked)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onLeash(event: PlayerLeashEntityEvent) = event.cancelFor(event.entity)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onTarget(event: EntityTargetEvent) = event.cancelFor(event.entity, event.target)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onMount(event: EntityMountEvent) = event.cancelFor(event.entity, event.mount)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onVehicleEnter(event: VehicleEnterEvent) = event.cancelFor(event.entered)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onPortal(event: EntityPortalEvent) = event.cancelFor(event.entity)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onTransform(event: EntityTransformEvent) = event.cancelFor(event.entity)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onPickup(event: EntityPickupItemEvent) = event.cancelFor(event.entity)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onDropItem(event: EntityDropItemEvent) = event.cancelFor(event.entity)

    // An operator can kill all entities with a command.
    @EventHandler(priority = EventPriority.LOWEST)
    fun onDeath(event: EntityDeathEvent) {
        if (!event.entity.isCosmetic()) return
        event.drops.clear()
        event.droppedExp = 0
    }

    private fun Cancellable.cancelFor(vararg entities: Entity?) {
        if (entities.any { it?.isCosmetic() == true }) isCancelled = true
    }
}
