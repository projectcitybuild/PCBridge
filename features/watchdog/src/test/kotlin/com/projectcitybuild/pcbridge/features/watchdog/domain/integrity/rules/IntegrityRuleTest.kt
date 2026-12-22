package com.projectcitybuild.pcbridge.features.watchdog.domain.integrity.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.AttributeModifierIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.EnchantmentIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidAttributeModifierRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidDurabilityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeEnchantmentLevelRule
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class IntegrityRuleTest {
    @Test
    fun `item material rule ignores valid items and empty air`() {
        assertTrue(InvalidMaterialRule.inspect("STONE", isItem = true, amount = 1).isEmpty())
        assertTrue(InvalidMaterialRule.inspect("AIR", isItem = null, amount = 0).isEmpty())
    }

    @Test
    fun `item material rule flags non-item and positive air stacks`() {
        assertEquals(1, InvalidMaterialRule.inspect("FURNACE", isItem = false, amount = 1).size)
        assertEquals(
            "material=AIR,amount=1",
            InvalidMaterialRule.inspect("AIR", isItem = null, amount = 1).single().evidence,
        )
    }

    @Test
    fun `non-finite attribute modifier is reported with bounded evidence`() {
        val findings = InvalidAttributeModifierRule.inspect(
            listOf(
                AttributeModifierIntegrityData(
                    attributeKey = "minecraft:generic.attack_damage",
                    modifierKey = "pcbridge:test_modifier",
                    operation = "ADD_NUMBER",
                    value = Double.NaN,
                ),
            ),
        )

        assertEquals(1, findings.size)
        assertTrue(findings.single().evidence.contains("value=NaN"))
        assertTrue(findings.single().evidence.contains("generic.attack_damage"))
    }

    @Test
    fun `valid finite attribute modifier is ignored`() {
        val findings = InvalidAttributeModifierRule.inspect(
            listOf(
                AttributeModifierIntegrityData(
                    attributeKey = "minecraft:generic.attack_damage",
                    modifierKey = "pcbridge:test_modifier",
                    operation = "ADD_NUMBER",
                    value = 10.0,
                ),
            ),
        )

        assertTrue(findings.isEmpty())
    }

    @Test
    fun `malformed attribute and operation identifiers are reported`() {
        val findings = InvalidAttributeModifierRule.inspect(
            listOf(
                AttributeModifierIntegrityData(
                    attributeKey = "invalid key",
                    modifierKey = "pcbridge:test_modifier",
                    operation = "UNKNOWN",
                    value = 1.0,
                ),
            ),
        )

        assertEquals(1, findings.size)
        assertTrue(findings.single().evidence.contains("operation=UNKNOWN"))
    }

    @Test
    fun `damage metadata on a material without durability is ignored`() {
        val meta = mock<Damageable>()
        whenever(meta.damage).thenReturn(3)
        whenever(meta.hasDamage()).thenReturn(true)
        val item = mock<ItemStack>()
        whenever(item.itemMeta).thenReturn(meta)

        assertTrue(
            InvalidDurabilityRule
                .inspect(
                    item,
                    context(item, material = Material.PLAYER_HEAD, maxDurability = 0),
                ).isEmpty(),
        )
    }

    @Test
    fun `damage at the maximum durability boundary is valid`() {
        val meta = mock<Damageable>()
        whenever(meta.damage).thenReturn(1561)
        whenever(meta.hasDamage()).thenReturn(true)
        val item = mock<ItemStack>()
        whenever(item.itemMeta).thenReturn(meta)

        assertTrue(
            InvalidDurabilityRule
                .inspect(
                    item,
                    context(item, material = Material.DIAMOND_SWORD, maxDurability = 1561),
                ).isEmpty(),
        )
    }

    @Test
    fun `negative damage is invalid`() {
        val meta = mock<Damageable>()
        whenever(meta.damage).thenReturn(-1)
        whenever(meta.hasDamage()).thenReturn(true)
        val item = mock<ItemStack>()
        whenever(item.itemMeta).thenReturn(meta)

        assertEquals(
            "damage=-1,max_durability=1561",
            InvalidDurabilityRule
                .inspect(
                    item,
                    context(item, material = Material.DIAMOND_SWORD, maxDurability = 1561),
                ).single()
                .evidence,
        )
    }

    @Test
    fun `only enchantment levels outside the supported range are reported`() {
        val findings = OutOfRangeEnchantmentLevelRule.inspect(
            listOf(0, 1, 5, 6).map { level ->
                EnchantmentIntegrityData("minecraft:sharpness", level, minimumLevel = 1, maximumLevel = 5)
            },
        )

        assertEquals(
            listOf(
                "enchantment=minecraft:sharpness,level=0,allowed=1..5",
                "enchantment=minecraft:sharpness,level=6,allowed=1..5",
            ),
            findings.map { it.evidence },
        )
    }

    @Test
    fun `damage above the material maximum is invalid`() {
        val meta = mock<Damageable>()
        whenever(meta.damage).thenReturn(1562)
        whenever(meta.hasDamage()).thenReturn(true)
        val item = mock<ItemStack>()
        whenever(item.itemMeta).thenReturn(meta)

        assertEquals(
            "damage=1562,max_durability=1561",
            InvalidDurabilityRule
                .inspect(
                    item,
                    context(item, material = Material.DIAMOND_SWORD, maxDurability = 1561),
                ).single()
                .evidence,
        )
    }

    private fun context(
        item: ItemStack,
        material: Material,
        maxDurability: Int,
    ) = ItemInspectionContext(
        location = "inventory[0]",
        isNested = false,
        nestingDepth = 0,
        remainingInspectionBudget = 8,
        material = material,
        amount = 1,
        maxStackSize = 64,
        maxDurability = maxDurability,
        item = item,
    )
}
