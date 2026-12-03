package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.EnchantmentIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OutOfRangeEnchantmentLevelRuleTest {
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
}
