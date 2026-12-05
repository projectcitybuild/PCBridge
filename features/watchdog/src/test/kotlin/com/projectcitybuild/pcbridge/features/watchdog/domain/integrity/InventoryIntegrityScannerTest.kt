package com.projectcitybuild.pcbridge.features.watchdog.domain.integrity

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.EnchantmentIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanLimits
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidAttributeModifierRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidDurabilityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeEnchantmentLevelRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeStackSizeRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.inventory.meta.BundleMeta
import org.bukkit.inventory.meta.Damageable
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
    fun `valid player inventory produces no findings and includes configured sections`() {
        val player = mock<Player>()
        val inventory = mock<PlayerInventory>()
        whenever(player.inventory).thenReturn(inventory)
        val validStack = item(Material.STONE, amount = 1)
        whenever(inventory.storageContents).thenReturn(arrayOf(validStack))
        whenever(inventory.armorContents).thenReturn(emptyArray())
        whenever(inventory.itemInOffHand).thenReturn(null)

        val result = InventoryIntegrityScanner(logger, itemIntegrityRules = scannerRules).scan(player)

        assertTrue(result.findings.isEmpty())
        assertEquals(1, result.inspectedItems)
        assertTrue(result.durationNanos >= 0)
    }

    @Test
    fun `empty air stacks are ignored but positive air stacks are reported`() {
        val result = InventoryIntegrityScanner(
            logger,
            itemIntegrityRules = listOf(InvalidMaterialRule),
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
    fun `existing stack size and enchantment checks remain active`() {
        val overstacked = item(Material.STONE, amount = 65)
        val scanner = InventoryIntegrityScanner(logger, itemIntegrityRules = scannerRules)
        val result = scanner.scan(listOf(InventoryItemReference("inventory[0]", overstacked)))

        val finding = result.findings.single()
        assertEquals("item.stack_size_out_of_range", finding.ruleIdentifier)
        assertEquals(IntegritySeverity.HIGH, finding.severity)
        assertEquals("inventory[0]", finding.location)
        assertEquals("minecraft:stone", finding.itemMetadata["material"])
        assertEquals("amount=65,max_stack_size=64", finding.evidence)
        assertEquals(64, finding.itemFingerprint.length)

        val enchantmentFindings = OutOfRangeEnchantmentLevelRule.inspect(
            listOf(
                EnchantmentIntegrityData(
                    key = "minecraft:sharpness",
                    level = 6,
                    minimumLevel = 1,
                    maximumLevel = 5,
                ),
            ),
        )
        assertEquals("enchantment=minecraft:sharpness,level=6,allowed=1..5", enchantmentFindings.single().evidence)
    }

    @Test
    fun `durability outside its material range produces a finding`() {
        val damageable = mock<Damageable>()
        whenever(damageable.damage).thenReturn(-1)
        whenever(damageable.hasDamage()).thenReturn(true)
        val sword = item(Material.DIAMOND_SWORD, amount = 1, meta = damageable)
        val findings = InvalidDurabilityRule.inspect(
            sword,
            ItemInspectionContext(
                location = "inventory[0]",
                isNested = false,
                nestingDepth = 0,
                remainingInspectionBudget = 10,
                material = Material.DIAMOND_SWORD,
                amount = 1,
                maxStackSize = 1,
                maxDurability = 1561,
                item = sword,
            ),
        )

        assertEquals("damage=-1,max_durability=1561", findings.single().evidence)
    }

    @Test
    fun `one metadata read failure is reported once and does not stop later items`() {
        val broken = mock<ItemStack>()
        whenever(broken.type).thenReturn(Material.STONE)
        whenever(broken.amount).thenReturn(1)
        whenever(broken.maxStackSize).thenReturn(64)
        whenever(broken.itemMeta).thenThrow(IllegalArgumentException("private metadata"))
        val result = InventoryIntegrityScanner(
            logger,
            limits = IntegrityScanLimits(maxDurationNanos = 1_000_000_000),
            itemIntegrityRules = scannerRules,
        ).scan(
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
            override val severity = IntegritySeverity.MEDIUM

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
            override val severity = IntegritySeverity.MEDIUM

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
        val bundleMeta = mock<BundleMeta>()
        whenever(bundleMeta.items).thenReturn(listOf(child))
        val bundle = item(Material.BUNDLE, amount = 1, meta = bundleMeta)

        val result = InventoryIntegrityScanner(logger, itemIntegrityRules = scannerRules).scan(
            listOf(InventoryItemReference("inventory[0]", bundle)),
        )

        assertEquals(1, result.inspectedItems)
        assertTrue(result.findings.isEmpty())
        assertTrue(result.truncated)
    }

    @Test
    fun `scanner enforces the total inspected item limit`() {
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            limits = IntegrityScanLimits(maxItems = 1),
            itemIntegrityRules = scannerRules,
        )
        val result = scanner.scan(
            listOf(
                InventoryItemReference("inventory[0]", item(Material.STONE, amount = 65)),
                InventoryItemReference("inventory[1]", item(Material.STONE, amount = 65)),
            ),
        )

        assertEquals(1, result.inspectedItems)
        assertEquals(1, result.findings.size)
        assertTrue(result.truncated)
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
