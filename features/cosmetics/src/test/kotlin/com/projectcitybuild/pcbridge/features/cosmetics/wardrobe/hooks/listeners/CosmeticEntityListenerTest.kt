package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.listeners

import org.bukkit.entity.Cat
import org.bukkit.entity.Entity
import org.bukkit.entity.Firework
import org.bukkit.entity.Mannequin
import org.bukkit.entity.Player
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class CosmeticEntityListenerTest {
    private val listener = CosmeticEntityListener()

    // This tag is on the entities that a different engine version made.
    private fun <E : Entity> E.asCosmetic() = also { whenever(it.scoreboardTags).thenReturn(setOf("pcbridge_cosmetic")) }

    private fun damage(
        victim: Entity,
        damager: Entity,
    ) = mock<EntityDamageByEntityEvent>().also {
        whenever(it.entity).thenReturn(victim)
        whenever(it.damager).thenReturn(damager)
    }

    private fun interaction(entity: Entity) = mock<PlayerInteractEntityEvent>().also {
        whenever(it.rightClicked).thenReturn(entity)
    }

    @Test
    fun `a pet takes no damage, and a show firework causes none`() {
        val attackOnPet = damage(victim = mock<Cat>().asCosmetic(), damager = mock<Player>())
        val fireworkOnPlayer = damage(victim = mock<Player>(), damager = mock<Firework>().asCosmetic())
        val usual = damage(victim = mock<Cat>(), damager = mock<Player>())

        listOf(attackOnPet, fireworkOnPlayer, usual).forEach(listener::onDamage)

        verify(attackOnPet).isCancelled = true
        verify(fireworkOnPlayer).isCancelled = true
        verify(usual, never()).isCancelled = any()
    }

    @Test
    fun `a player cannot use a pet, but can use other animals`() {
        val pet = interaction(mock<Cat>().asCosmetic())
        val animal = interaction(mock<Cat>())

        listener.onInteract(pet)
        listener.onInteract(animal)

        verify(pet).isCancelled = true
        verify(animal, never()).isCancelled = any()
    }

    @Test
    fun `a photo pose does not drop a copy of the equipment`() {
        val drops = mutableListOf(mock<ItemStack>())
        val mannequin = mock<Mannequin>().asCosmetic()
        val event = mock<EntityDeathEvent>()
        whenever(event.entity).thenReturn(mannequin)
        whenever(event.drops).thenReturn(drops)

        listener.onDeath(event)

        assertTrue(drops.isEmpty())
    }
}
