package com.projectcitybuild.pcbridge.features.watchdog.domain.integrity

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeStackSizeRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.watchdogItemIntegrityRules
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.logging.Logger

class InventoryIntegrityRemoteConfigTest {
    private val logger = Logger.getLogger("InventoryIntegrityRemoteConfigTest")

    @Test
    fun `remote config disables an existing material check`() {
        val air = item(Material.AIR, amount = 1, maxStackSize = 64)
        val configured = watchdogItemIntegrityRules(
            RemoteConfigKeyValues.ItemIntegrity(
                invalidMaterial = RemoteConfigKeyValues.RuleSettings(enabled = false),
            ),
            logger,
        )
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            itemIntegrityRules = listOf(InvalidMaterialRule),
            potionRules = { emptyList() },
            configuredRules = { listOf(configured.single { it.identifier == "item.invalid_material" }) },
        )

        assertFalse(
            scanner.scan(listOf(InventoryItemReference("inventory[0]", air)))
                .findings
                .any { it.ruleIdentifier == "item.invalid_material" },
        )
    }

    @Test
    fun `remote config dynamically enables stack-size checks and changes severities`() {
        var stackRuleEnabled = false
        val config = {
            RemoteConfigKeyValues.ItemIntegrity(
                stackSizeOutOfRange = RemoteConfigKeyValues.RuleSettings(
                    enabled = stackRuleEnabled,
                    severity = "critical",
                ),
                enchantmentLevelOutOfRange = RemoteConfigKeyValues.RuleSettings(severity = "medium"),
            )
        }
        val overstacked = item(Material.STONE, amount = 65, maxStackSize = 64)
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            itemIntegrityRules = listOf(OutOfRangeStackSizeRule),
            potionRules = { emptyList() },
            configuredRules = {
                listOf(
                    watchdogItemIntegrityRules(config(), logger)
                        .single { it.identifier == "item.stack_size_out_of_range" },
                )
            },
        )

        assertTrue(
            scanner.scan(listOf(InventoryItemReference("inventory[0]", overstacked)))
                .findings
                .isEmpty(),
        )

        stackRuleEnabled = true
        val finding = scanner.scan(listOf(InventoryItemReference("inventory[0]", overstacked)))
            .findings
            .single()

        assertEquals("item.stack_size_out_of_range", finding.ruleIdentifier)
        assertEquals(IntegritySeverity.CRITICAL, finding.severity)
        assertEquals(
            IntegritySeverity.MEDIUM,
            watchdogItemIntegrityRules(config(), logger)
                .single { it.identifier == "item.enchantment_level_out_of_range" }
                .severity,
        )
    }

    @Test
    fun `default remote settings preserve existing enabled integrity rules`() {
        val rules = watchdogItemIntegrityRules(
            RemoteConfigKeyValues.ItemIntegrity(),
            logger,
        )

        assertTrue(rules.any { it.identifier == "item.invalid_durability" })
        assertTrue(rules.any { it.identifier == "item.invalid_attribute_modifier" })
        assertEquals(
            IntegritySeverity.HIGH,
            rules.single { it.identifier == "item.stack_size_out_of_range" }.severity,
        )
    }

    private fun item(
        material: Material,
        amount: Int,
        maxStackSize: Int,
    ): ItemStack = mock<ItemStack>().also {
        whenever(it.type).thenReturn(material)
        whenever(it.amount).thenReturn(amount)
        whenever(it.maxStackSize).thenReturn(maxStackSize)
        whenever(it.enchantments).thenReturn(emptyMap())
    }
}
