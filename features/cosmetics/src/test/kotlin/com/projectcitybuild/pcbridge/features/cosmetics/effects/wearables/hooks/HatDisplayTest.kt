package com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.HatStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.WearableSlots
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class HatDisplayTest {
    private val hatItem = mock<ItemStack>()
    private val helmet = mock<ItemStack>()
    private val inventory = mock<PlayerInventory>()
    private val wardrobe = mock<Wardrobe>()
    private val audience = mock<CosmeticAudience>()
    private val hats = HatDisplay(wardrobe) { hatItem }
    private val wearer = player(1).also { whenever(it.inventory).thenReturn(inventory) }
    private val viewer = player(2)
    private val seen = mutableListOf<ItemStack?>()

    init {
        whenever(wardrobe.worn(any(), eq(WearableSlots.HAT))).thenReturn(HatStyle(Material.CAKE))
        whenever(viewer.sendEquipmentChange(any(), any<EquipmentSlot>(), anyOrNull())).thenAnswer { seen.add(it.getArgument(2)) }
        viewers(wearer, viewer)
    }

    private fun player(id: Int) = mock<Player>().also {
        whenever(it.entityId).thenReturn(id)
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.isOnline).thenReturn(true)
    }

    private fun viewers(vararg players: Player) = whenever(audience.viewersOf(wearer)).thenReturn(players.toList())

    private fun tick(number: Long = 5) = hats.tick(
        CosmeticFrame(
            number,
            CosmeticLoad.FULL,
            listOf(FramePlayer(wearer, Location(null, 0.0, 0.0, 0.0), Movement.IDLE, audience)),
        ),
    )

    @Test
    fun `other players see the hat, but the wearer does not get it`() {
        repeat(2) { tick() }

        assertEquals(listOf<ItemStack?>(hatItem), seen)
        verify(wearer, never()).sendEquipmentChange(any(), any<EquipmentSlot>(), anyOrNull())
    }

    @Test
    fun `a real helmet replaces the hat`() {
        tick()
        whenever(inventory.helmet).thenReturn(helmet)

        repeat(2) { tick() }

        assertEquals(listOf<ItemStack?>(hatItem, helmet), seen)
    }

    @Test
    fun `the hat goes away for a viewer who hides effects, and at a hot reload`() {
        tick()
        viewers(wearer)
        tick()
        assertEquals(listOf<ItemStack?>(hatItem, null), seen)

        viewers(wearer, viewer)
        tick()
        hats.stop()
        assertEquals(listOf<ItemStack?>(hatItem, null, hatItem, null), seen)
    }
}
