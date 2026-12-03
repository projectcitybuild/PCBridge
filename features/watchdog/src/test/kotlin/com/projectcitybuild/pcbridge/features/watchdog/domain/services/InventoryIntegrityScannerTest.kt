package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.EnchantmentIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryScanLimits
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeEnchantmentLevelRule
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.inventory.meta.BundleMeta
import org.bukkit.inventory.meta.ItemMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.logging.Logger

class InventoryIntegrityScannerTest {
    private val logger = Logger.getLogger("InventoryIntegrityScannerTest")

    @Test
    fun `valid player inventory produces no findings`() {
        val player = mock<Player>()
        val inventory = mock<PlayerInventory>()
        val stack = validItem()
        whenever(player.inventory).thenReturn(inventory)
        whenever(inventory.storageContents).thenReturn(arrayOf(stack))
        whenever(inventory.armorContents).thenReturn(emptyArray())
        whenever(inventory.itemInOffHand).thenReturn(null)

        val result = InventoryIntegrityScanner(logger).scan(player)

        assertTrue(result.findings.isEmpty())
        assertEquals(1, result.inspectedItems)
    }

    @Test
    fun `ender chest items are scanned with their own locations`() {
        val player = mock<Player>()
        val inventory = mock<PlayerInventory>()
        val enderChest = mock<Inventory>()
        val overstackedItem = item(amount = 65)
        whenever(player.inventory).thenReturn(inventory)
        whenever(inventory.storageContents).thenReturn(emptyArray())
        whenever(inventory.armorContents).thenReturn(emptyArray())
        whenever(inventory.itemInOffHand).thenReturn(null)
        whenever(player.enderChest).thenReturn(enderChest)
        whenever(enderChest.contents).thenReturn(arrayOf(null, overstackedItem))

        val result = InventoryIntegrityScanner(logger).scan(player)

        assertEquals(1, result.inspectedItems)
        assertEquals("ender_chest[1]", result.findings.single().location)
        assertEquals("item.stack_size_out_of_range", result.findings.single().ruleIdentifier)
    }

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

    @Test
    fun `out of range enchantment level produces a finding`() {
        val result = OutOfRangeEnchantmentLevelRule.inspect(
            ItemIntegrityData(
                material = "minecraft:diamond_sword",
                amount = 1,
                maxStackSize = 1,
                enchantments = listOf(
                    EnchantmentIntegrityData(
                        key = "minecraft:sharpness",
                        level = 6,
                        minimumLevel = 1,
                        maximumLevel = 5,
                    ),
                ),
            ),
        )

        val finding = result.single()
        assertEquals("item.enchantment_level_out_of_range", finding.identifier)
        assertTrue(finding.evidence.contains("level=6"))
    }

    @Test
    fun `matching item data produces a stable fingerprint regardless of location`() {
        val scanner = InventoryIntegrityScanner(logger)
        val first = scanner.scan(listOf(InventoryItemReference("inventory[0]", item(amount = 65))))
        val second = scanner.scan(listOf(InventoryItemReference("armor[1]", item(amount = 65))))

        assertEquals(first.findings.single().itemFingerprint, second.findings.single().itemFingerprint)
    }

    @Test
    fun `nested containers respect the configured depth limit`() {
        val child = item(amount = 65)
        val bundleMeta = mock<BundleMeta>()
        whenever(bundleMeta.items).thenReturn(listOf(child))
        val bundle = item(Material.BUNDLE, amount = 1, meta = bundleMeta)
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            limits = InventoryScanLimits(maxDepth = 0),
        )

        val result = scanner.scan(listOf(InventoryItemReference("inventory[0]", bundle)))

        assertTrue(result.findings.isEmpty())
        assertEquals(1, result.inspectedItems)
        assertTrue(result.truncated)
    }

    @Test
    fun `scanner enforces the total inspected item limit`() {
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            limits = InventoryScanLimits(maxItems = 1),
        )

        val result = scanner.scan(
            listOf(
                InventoryItemReference("inventory[0]", item(amount = 65)),
                InventoryItemReference("inventory[1]", item(amount = 65)),
            ),
        )

        assertEquals(1, result.inspectedItems)
        assertEquals(1, result.findings.size)
        assertTrue(result.truncated)
    }

    @Test
    fun `an item inspection failure does not abort later items`() {
        val broken = mock<ItemStack>()
        whenever(broken.type).thenThrow(IllegalStateException("broken item"))
        val scanner = InventoryIntegrityScanner(logger)

        val result = scanner.scan(
            listOf(
                InventoryItemReference("inventory[0]", broken),
                InventoryItemReference("inventory[1]", item(amount = 65)),
            ),
        )

        assertEquals(1, result.failedItems)
        assertEquals("item.stack_size_out_of_range", result.findings.single().ruleIdentifier)
        assertFalse(result.truncated)
    }

    private fun validItem() = item(amount = 1)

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
