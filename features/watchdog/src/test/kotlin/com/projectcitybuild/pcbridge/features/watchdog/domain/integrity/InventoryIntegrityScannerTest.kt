package com.projectcitybuild.pcbridge.features.watchdog.domain.integrity

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SecurityAlertSeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanLimits
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidAttributeModifierRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeEnchantmentLevelRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeStackSizeRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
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
    fun `finds an invalid item in each part of the inventory of a player`() {
        val player = mock<Player>()
        val inventory = mock<PlayerInventory>()
        val enderChest = mock<Inventory>()
        whenever(player.inventory).thenReturn(inventory)
        whenever(player.enderChest).thenReturn(enderChest)
        val valid = item(Material.STONE, amount = 64)
        val invalid = item(Material.STONE, amount = 65)
        whenever(inventory.storageContents).thenReturn(arrayOf(valid, null, invalid))
        whenever(inventory.armorContents).thenReturn(arrayOf(null, invalid))
        whenever(inventory.itemInOffHand).thenReturn(invalid)
        whenever(enderChest.contents).thenReturn(arrayOf(valid, invalid))

        val result = scanner().scan(player)

        assertEquals(
            listOf("inventory[2]", "armor[1]", "offhand", "ender_chest[1]"),
            result.findings.map { it.location },
        )
        assertEquals(6, result.inspectedItems)
        assertFalse(result.truncated)
    }

    @Test
    fun `empty air stacks are ignored but positive air stacks are reported`() {
        val result = InventoryIntegrityScanner(
            logger,
            itemIntegrityRules = listOf(InvalidMaterialRule),
            nanoTime = { 0L },
        ).scan(
            listOf(
                InventoryItemReference("inventory[0]", item(Material.AIR, amount = 0)),
                InventoryItemReference("inventory[1]", item(Material.AIR, amount = 1)),
            ),
        )

        assertEquals(1, result.inspectedItems)
        assertEquals(listOf("item.invalid_material"), result.findings.map { it.ruleIdentifier })
    }

    @Test
    fun `a finding identifies the item and the problem`() {
        val overstacked = item(Material.STONE, amount = 65)

        val finding = scanner()
            .scan(listOf(InventoryItemReference("inventory[0]", overstacked)))
            .findings
            .single()

        assertEquals("item.stack_size_out_of_range", finding.ruleIdentifier)
        assertEquals(SecurityAlertSeverity.high, finding.severity)
        assertEquals("inventory[0]", finding.location)
        assertEquals("minecraft:stone", finding.itemMetadata["material"])
        assertEquals("amount=65,max_stack_size=64", finding.evidence)
    }

    @Test
    fun `one metadata read failure is reported once and does not stop later items`() {
        val broken = mock<ItemStack>()
        whenever(broken.type).thenReturn(Material.STONE)
        whenever(broken.amount).thenReturn(1)
        whenever(broken.maxStackSize).thenReturn(64)
        whenever(broken.itemMeta).thenThrow(IllegalArgumentException("private metadata"))
        val result = scanner().scan(
            listOf(
                InventoryItemReference("inventory[0]", broken),
                InventoryItemReference("inventory[1]", item(Material.STONE, amount = 65)),
            ),
        )

        assertEquals(1, result.failedItems)
        assertEquals(1, result.findings.count { it.ruleIdentifier == "item.metadata_parse_failure" })
        val metadataFinding = result.findings.first { it.ruleIdentifier == "item.metadata_parse_failure" }
        assertEquals("exception=IllegalArgumentException", metadataFinding.evidence)
        assertEquals("minecraft:stone", metadataFinding.itemMetadata["material"])
        assertTrue(result.findings.any { it.ruleIdentifier == "item.stack_size_out_of_range" })
        assertFalse(result.truncated)
    }

    @Test
    fun `a rule failure does not abort later rules for the same item`() {
        val failingRule = object : ItemIntegrityRule {
            override val identifier = "item.test_failure"
            override val severity = SecurityAlertSeverity.medium

            override fun inspect(
                item: ItemStack,
                context: ItemInspectionContext,
            ): List<IntegrityRuleFinding> {
                error("rule failure")
            }
        }
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            itemIntegrityRules = listOf(failingRule, OutOfRangeStackSizeRule),
            nanoTime = { 0L },
        )

        val result = scanner.scan(listOf(InventoryItemReference("inventory[0]", item(Material.STONE, amount = 65))))

        assertTrue(result.findings.any { it.ruleIdentifier == "item.metadata_parse_failure" })
        assertTrue(result.findings.any { it.ruleIdentifier == "item.stack_size_out_of_range" })
        assertEquals(1, result.failedItems)
    }

    @Test
    fun `finding limits deduplicate repeated rule output and mark the scan incomplete`() {
        val duplicateRule = object : ItemIntegrityRule {
            override val identifier = "item.duplicate"
            override val severity = SecurityAlertSeverity.medium

            override fun inspect(
                item: ItemStack,
                context: ItemInspectionContext,
            ) = listOf(
                IntegrityRuleFinding("x".repeat(300), "evidence".repeat(40)),
                IntegrityRuleFinding("x".repeat(300), "evidence".repeat(40)),
            )
        }
        val limitedScanner = InventoryIntegrityScanner(
            logger = logger,
            limits = IntegrityScanLimits(maxFindings = 1),
            itemIntegrityRules = listOf(duplicateRule),
            nanoTime = { 0L },
        )
        val result = limitedScanner.scan(
            listOf(
                InventoryItemReference("inventory[0]", item(Material.STONE, amount = 1)),
                InventoryItemReference("inventory[1]", item(Material.DIRT, amount = 1)),
            ),
        )

        assertEquals(1, result.findings.size)
        assertEquals(
            256,
            result.findings
                .single()
                .explanation.length,
        )
        assertEquals(
            256,
            result.findings
                .single()
                .evidence.length,
        )
        assertTrue(result.truncated)
    }

    @Test
    fun `nested containers are not inspected by default and mark the scan incomplete`() {
        val child = item(Material.STONE, amount = 65)

        val result = scanner().scan(
            listOf(InventoryItemReference("inventory[0]", bundle(listOf(child)))),
        )

        assertEquals(1, result.inspectedItems)
        assertTrue(result.findings.isEmpty())
        assertTrue(result.truncated)
    }

    @Test
    fun `nested containers are inspected only to the configured depth`() {
        val deepest = item(Material.STONE, amount = 65)
        val inner = bundle(listOf(deepest))
        val outer = bundle(listOf(item(Material.STONE, amount = 65), inner))

        val result = scanner(IntegrityScanLimits(maxDepth = 1)).scan(
            listOf(InventoryItemReference("inventory[0]", outer)),
        )

        assertEquals(listOf("inventory[0]/bundle[0]"), result.findings.map { it.location })
        assertEquals(3, result.inspectedItems)
        assertTrue(result.truncated)
    }

    @Test
    fun `a scan stops at the time limit and keeps the findings it has`() {
        var now = 0L
        val slowRule = object : ItemIntegrityRule by OutOfRangeStackSizeRule {
            override fun inspect(
                item: ItemStack,
                context: ItemInspectionContext,
            ): List<IntegrityRuleFinding> {
                now += 60
                return OutOfRangeStackSizeRule.inspect(item, context)
            }
        }
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            limits = IntegrityScanLimits(maxDurationNanos = 100),
            itemIntegrityRules = listOf(slowRule),
            nanoTime = { now },
        )

        val result = scanner.scan(
            List(3) { InventoryItemReference("inventory[$it]", item(Material.STONE, amount = 65)) },
        )

        assertEquals(listOf("inventory[0]", "inventory[1]"), result.findings.map { it.location })
        assertTrue(result.truncated)
    }

    @Test
    fun `scanner enforces the total inspected item limit`() {
        val result = scanner(IntegrityScanLimits(maxItems = 1)).scan(
            listOf(
                InventoryItemReference("inventory[0]", item(Material.STONE, amount = 65)),
                InventoryItemReference("inventory[1]", item(Material.STONE, amount = 65)),
            ),
        )

        assertEquals(1, result.inspectedItems)
        assertEquals(1, result.findings.size)
        assertTrue(result.truncated)
    }

    /**
     * The time does not change, thus a slow computer cannot cause the time limit.
     */
    private fun scanner(limits: IntegrityScanLimits = IntegrityScanLimits()) = InventoryIntegrityScanner(
        logger = logger,
        limits = limits,
        itemIntegrityRules = scannerRules,
        nanoTime = { 0L },
    )

    private fun bundle(items: List<ItemStack>): ItemStack {
        val meta = mock<BundleMeta>()
        whenever(meta.items).thenReturn(items)
        return item(Material.BUNDLE, amount = 1, meta = meta)
    }

    private fun item(
        material: Material,
        amount: Int,
        meta: ItemMeta? = null,
    ): ItemStack = mock<ItemStack>().also {
        whenever(it.type).thenReturn(material)
        whenever(it.amount).thenReturn(amount)
        whenever(it.maxStackSize).thenReturn(64)
        whenever(it.enchantments).thenReturn(emptyMap())
        whenever(it.itemMeta).thenReturn(meta)
    }

    private val scannerRules = listOf(
        InvalidAttributeModifierRule,
        OutOfRangeStackSizeRule,
        OutOfRangeEnchantmentLevelRule,
    )
}
