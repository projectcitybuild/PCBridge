package com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks.PetFollower
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot

/**
 * Lets players stroke pets. CosmeticEntityListener cancels the event before this,
 * thus the click has no other effect on the pet.
 */
class PetInteractListener(
    private val pets: PetFollower,
) : Listener {
    @EventHandler
    fun onInteract(event: PlayerInteractEntityEvent) {
        // The server sends one event for each hand.
        if (event.hand != EquipmentSlot.HAND) return
        pets.stroke(event.player, event.rightClicked)
    }
}
