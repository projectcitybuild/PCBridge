package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.logging.Logger

class OutOfRangeStackSizeRuleTest {
    private val logger = Logger.getLogger("InventoryIntegrityScannerTest")

    @Test
    fun `out of range stack size produces a structured finding`() {
        val result = InventoryIntegrityScanner(logger).scan(
            listOf(InventoryItemReference("inventory[0]", item(amount = 65))),
        )

        val finding = result.findings.single()
        assertEquals("item.stack_size_out_of_range", finding.ruleIdentifier)
        assertEquals("inventory[0]", finding.location)
        assertEquals("minecraft:stone", finding.itemMetadata["material"])
        assertEquals("amount=65,max_stack_size=64", finding.evidence)
        assertEquals(64, finding.itemFingerprint.length)
    }

    private fun item(
        material: Material = Material.STONE,
        amount: Int,
        meta: ItemMeta? = null,
    ): ItemStack = mock<ItemStack>().also {
        whenever(it.type).thenReturn(material)
        whenever(it.amount).thenReturn(amount)
        whenever(it.maxStackSize).thenReturn(64)
        whenever(it.enchantments).thenReturn(emptyMap())
        whenever(it.itemMeta).thenReturn(meta)
    }
}
