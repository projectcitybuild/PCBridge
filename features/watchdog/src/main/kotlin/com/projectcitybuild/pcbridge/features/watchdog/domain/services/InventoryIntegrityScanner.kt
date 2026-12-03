package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.EnchantmentIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryIntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryScanLimits
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryScanResult
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityData
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InventoryIntegrityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeEnchantmentLevelRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeStackSizeRule
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.BundleMeta
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.logging.Level
import java.util.logging.Logger

class InventoryIntegrityScanner(
    private val logger: Logger,
    private val limits: InventoryScanLimits = InventoryScanLimits(),
    private val rules: List<InventoryIntegrityRule> = DEFAULT_RULES,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    fun scan(player: Player): InventoryScanResult {
        val inventory = player.inventory
        val roots = buildList {
            inventory.storageContents.forEachIndexed { index, item ->
                if (item != null) {
                    add(InventoryItemReference("inventory[$index]", item))
                }
            }
            inventory.armorContents.forEachIndexed { index, item ->
                if (item != null) {
                    add(InventoryItemReference("armor[$index]", item))
                }
            }
            inventory.itemInOffHand?.let {
                add(InventoryItemReference("offhand", it))
            }
            player.enderChest?.contents?.forEachIndexed { index, item ->
                if (item != null) {
                    add(InventoryItemReference("ender_chest[$index]", item))
                }
            }
        }
        return scan(roots)
    }

    fun scan(items: Iterable<InventoryItemReference>): InventoryScanResult {
        val startedAt = nanoTime()
        val pending = ArrayDeque<PendingItem>()
        val roots = items.iterator()
        var truncated = false
        while (pending.size < limits.maxItems) {
            if (nanoTime() - startedAt >= limits.maxDurationNanos) {
                truncated = true
                break
            }
            if (!roots.hasNext()) break
            pending.addLast(PendingItem(roots.next(), 0))
        }
        if (pending.size == limits.maxItems && roots.hasNext()) truncated = true
        val findings = mutableListOf<InventoryIntegrityFinding>()
        var inspectedItems = 0
        var failedItems = 0

        scanLoop@ while (pending.isNotEmpty()) {
            if (inspectedItems >= limits.maxItems || nanoTime() - startedAt >= limits.maxDurationNanos) {
                truncated = true
                break
            }

            val (reference, depth) = pending.removeFirst()
            val item = reference.item
            inspectedItems += 1
            try {
                if (item.type.name in AIR_MATERIAL_NAMES) continue

                val data = item.integrityData()
                val fingerprint = data.fingerprint()
                val metadata = data.metadata()
                for (rule in rules) {
                    for ((identifier, explanation, evidence) in rule.inspect(data)) {
                        if (findings.size >= limits.maxFindings) {
                            truncated = true
                            break@scanLoop
                        }
                        findings += InventoryIntegrityFinding(
                            ruleIdentifier = identifier.take(MAX_FIELD_LENGTH),
                            explanation = explanation.take(MAX_FIELD_LENGTH),
                            location = reference.location.take(MAX_LOCATION_LENGTH),
                            itemFingerprint = fingerprint,
                            itemMetadata = metadata,
                            evidence = evidence.take(MAX_EVIDENCE_LENGTH),
                        )
                    }
                }

                val children = item.nestedItems(reference.location)
                if (children.isNotEmpty()) {
                    if (depth >= limits.maxDepth) {
                        truncated = true
                    } else {
                        val remainingCapacity = limits.maxItems - inspectedItems - pending.size
                        if (children.size > remainingCapacity) {
                            truncated = true
                        }
                        children
                            .take(remainingCapacity.coerceAtLeast(0))
                            .asReversed()
                            .forEach { pending.addFirst(PendingItem(it, depth + 1)) }
                    }
                }
            } catch (failure: Exception) {
                failedItems += 1
                logger.log(
                    Level.WARNING,
                    "Failed to inspect inventory item at ${reference.location.take(MAX_LOCATION_LENGTH)}",
                    failure,
                )
            }
        }

        if (truncated) {
            logger.warning("Inventory scan reached a safety limit after inspecting $inspectedItems item(s)")
        }
        return InventoryScanResult(findings, inspectedItems, failedItems, truncated)
    }

    private fun ItemStack.nestedItems(location: String): List<InventoryItemReference> {
        val meta = itemMeta ?: return emptyList()
        val nested = mutableListOf<InventoryItemReference>()
        if (meta is BlockStateMeta) {
            val container = meta.blockState as? Container
            container?.inventory?.contents?.forEachIndexed { index, item ->
                if (item != null) nested += InventoryItemReference("$location/container[$index]", item)
            }
        }
        if (meta is BundleMeta) {
            meta.items.forEachIndexed { index, item ->
                nested += InventoryItemReference("$location/bundle[$index]", item)
            }
        }
        return nested
    }

    private fun ItemStack.integrityData(): ItemIntegrityData {
        val enchantmentData = enchantments.entries
            .sortedBy { it.key.key.toString() }
            .take(MAX_ENCHANTMENTS_PER_ITEM)
            .map { (enchantment, level) ->
                EnchantmentIntegrityData(
                    key = enchantment.key.toString().take(MAX_IDENTIFIER_LENGTH),
                    level = level,
                    minimumLevel = enchantment.startLevel,
                    maximumLevel = enchantment.maxLevel,
                )
            }
        return ItemIntegrityData(
            material = type.key.toString(),
            amount = amount,
            maxStackSize = maxStackSize,
            enchantments = enchantmentData,
        )
    }

    private fun ItemIntegrityData.metadata(): Map<String, String> {
        val enchantments = enchantments
            .joinToString(",") { "${it.key}=${it.level}" }
            .take(MAX_EVIDENCE_LENGTH)
        return mapOf(
            "material" to material.take(MAX_FIELD_LENGTH),
            "amount" to amount.toString(),
            "max_stack_size" to maxStackSize.toString(),
            "enchantments" to enchantments,
        )
    }

    private fun ItemIntegrityData.fingerprint(): String {
        val canonical = buildString {
            append(material)
            append("|amount=").append(amount)
            append("|max_stack_size=").append(maxStackSize)
            enchantments.forEach { enchantment ->
                append("|enchantment=")
                    .append(enchantment.key)
                    .append(':')
                    .append(enchantment.level)
            }
        }
        return sha256Hex(canonical)
    }

    private data class PendingItem(
        val reference: InventoryItemReference,
        val depth: Int,
    )

    private companion object {
        const val MAX_FIELD_LENGTH = 256
        const val MAX_LOCATION_LENGTH = 96
        const val MAX_EVIDENCE_LENGTH = 256
        const val MAX_IDENTIFIER_LENGTH = 128
        const val MAX_ENCHANTMENTS_PER_ITEM = 32

        val AIR_MATERIAL_NAMES = setOf("AIR", "CAVE_AIR", "VOID_AIR")
        val DEFAULT_RULES = listOf(
            OutOfRangeStackSizeRule,
            OutOfRangeEnchantmentLevelRule,
        )
    }
}

internal fun sha256Hex(value: String): String {
    val digest = MessageDigest
        .getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
