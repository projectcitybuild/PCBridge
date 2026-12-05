package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanLimits
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryItemReference
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemInspectionContext
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.ExcessivePotionEffectRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.IncompatiblePotionEffectsRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidAttributeModifierRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidDurabilityRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidPotionBaseTypeRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidPotionEffectRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.InvalidPotionMaterialRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.MetadataParseFailureRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeEnchantmentLevelRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeStackSizeRule
import org.bukkit.Material
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.BundleMeta
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.logging.Logger

class InventoryIntegrityScanner(
    private val logger: Logger,
    private val limits: IntegrityScanLimits = IntegrityScanLimits(),
    private val itemIntegrityRules: List<ItemIntegrityRule> = DEFAULT_RULES,
    private val nanoTime: () -> Long = System::nanoTime,
    private val potionRules: () -> List<ItemIntegrityRule> = { DEFAULT_POTION_RULES },
    private val configuredRules: () -> List<ItemIntegrityRule> = { emptyList() },
) {
    /**
     * Scans storage, armor, offhand, and ender-chest slots. Nested contents are bounded and
     * disabled by default; reaching a configured scan limit marks the result incomplete.
     */
    fun scan(player: Player): IntegrityScanResult {
        val inventory = player.inventory
        val roots = buildList {
            inventory.storageContents.forEachIndexed { index, item ->
                if (item != null) add(InventoryItemReference("inventory[$index]", item))
            }
            inventory.armorContents.forEachIndexed { index, item ->
                if (item != null) add(InventoryItemReference("armor[$index]", item))
            }
            inventory.itemInOffHand?.let {
                add(InventoryItemReference("offhand", it))
            }
            player.enderChest?.contents?.forEachIndexed { index, item ->
                if (item != null) add(InventoryItemReference("ender_chest[$index]", item))
            }
        }
        return scan(roots)
    }

    fun scan(items: Iterable<InventoryItemReference>): IntegrityScanResult {
        val startedAt = nanoTime()

        val configured = configuredRules()
        val configuredIdentifiers = configured.mapTo(mutableSetOf()) { it.identifier }
        val activeRules = itemIntegrityRules.filterNot { it.identifier in configuredIdentifiers } +
            configured +
            potionRules().filterNot { it.identifier in configuredIdentifiers }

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

        val findings = mutableListOf<IntegrityFinding>()
        val findingIdentities = mutableSetOf<FindingIdentity>()
        var inspectedItems = 0
        var failedItems = 0

        scanLoop@ while (pending.isNotEmpty()) {
            if (inspectedItems >= limits.maxItems || nanoTime() - startedAt >= limits.maxDurationNanos) {
                truncated = true
                break
            }

            val (reference, depth) = pending.removeFirst()
            var itemFailed = false

            val itemState = try {
                ItemState(
                    material = reference.item.type,
                    amount = reference.item.amount,
                    maxStackSize = reference.item.maxStackSize,
                )
            } catch (failure: Exception) {
                if (!addInspectionFailure(
                        findings = findings,
                        identities = findingIdentities,
                        location = reference.location,
                        material = null,
                        amount = null,
                        fingerprint = fingerprint("unknown", -1, -1),
                        failure = failure,
                    )
                ) {
                    truncated = true
                    break
                }
                inspectedItems += 1
                failedItems += 1
                continue
            }

            if (itemState.material?.name in AIR_MATERIAL_NAMES && itemState.amount <= 0) continue
            inspectedItems += 1

            val context = ItemInspectionContext(
                location = reference.location,
                isNested = depth > 0,
                nestingDepth = depth,
                remainingInspectionBudget = limits.maxItems - inspectedItems - pending.size,
                material = itemState.material,
                amount = itemState.amount,
                maxStackSize = itemState.maxStackSize,
                item = reference.item,
            )
            val itemFingerprint = fingerprint(
                material = context.materialIdentifier() ?: "unknown",
                amount = itemState.amount,
                maxStackSize = itemState.maxStackSize,
            )

            for (rule in activeRules) {
                val completeFindings = try {
                    rule.inspect(reference.item, context).map { finding ->
                        IntegrityFinding(
                            ruleIdentifier = rule.identifier,
                            severity = rule.severity,
                            explanation = finding.explanation,
                            location = reference.location,
                            itemFingerprint = itemFingerprint,
                            itemMetadata = itemMetadata(context, itemState.amount),
                            evidence = finding.evidence,
                        )
                    }
                } catch (failure: Exception) {
                    itemFailed = true
                    val metadataFailure = MetadataParseFailureRule.inspectionFailure(failure)
                    listOf(
                        IntegrityFinding(
                            ruleIdentifier = MetadataParseFailureRule.identifier,
                            severity = MetadataParseFailureRule.severity,
                            explanation = metadataFailure.explanation,
                            location = reference.location.take(MAX_LOCATION_LENGTH),
                            itemFingerprint = itemFingerprint,
                            itemMetadata = itemMetadata(context, itemState.amount),
                            evidence = metadataFailure.evidence.take(MAX_EVIDENCE_LENGTH),
                        ),
                    )
                }

                for (completeFinding in completeFindings) {
                    if (!recordFinding(completeFinding, findings, findingIdentities)) {
                        truncated = true
                        break@scanLoop
                    }
                }
            }

            try {
                val children = reference.item.nestedItems(context)
                if (children.isNotEmpty()) {
                    if (depth >= limits.maxDepth) {
                        truncated = true
                    } else {
                        val remainingCapacity = limits.maxItems - inspectedItems - pending.size
                        if (children.size > remainingCapacity) truncated = true
                        children
                            .take(remainingCapacity.coerceAtLeast(0))
                            .asReversed()
                            .forEach { pending.addFirst(PendingItem(it, depth + 1)) }
                    }
                }
            } catch (failure: Exception) {
                itemFailed = true
                if (!addInspectionFailure(
                        findings = findings,
                        identities = findingIdentities,
                        location = reference.location,
                        material = context.materialIdentifier(),
                        amount = itemState.amount,
                        fingerprint = itemFingerprint,
                        failure = failure,
                    )
                ) {
                    truncated = true
                    break@scanLoop
                }
            }

            if (itemFailed) failedItems += 1
        }

        if (truncated) {
            logger.warning("Inventory scan reached a safety limit after inspecting $inspectedItems item(s)")
        }
        return IntegrityScanResult(
            findings = findings,
            inspectedItems = inspectedItems,
            failedItems = failedItems,
            truncated = truncated,
            durationNanos = (nanoTime() - startedAt).coerceAtLeast(0),
        )
    }

    private fun ItemStack.nestedItems(context: ItemInspectionContext): List<InventoryItemReference> {
        val meta = context.readItemMeta().getOrThrow() ?: return emptyList()
        val nested = mutableListOf<InventoryItemReference>()
        if (meta is BlockStateMeta) {
            val container = meta.blockState as? Container
            container?.inventory?.contents?.forEachIndexed { index, item ->
                if (item != null) nested += InventoryItemReference("${context.location}/container[$index]", item)
            }
        }
        if (meta is BundleMeta) {
            meta.items.forEachIndexed { index, item ->
                nested += InventoryItemReference("${context.location}/bundle[$index]", item)
            }
        }
        return nested
    }

    private fun addInspectionFailure(
        findings: MutableList<IntegrityFinding>,
        identities: MutableSet<FindingIdentity>,
        location: String,
        material: String?,
        amount: Int?,
        fingerprint: String,
        failure: Exception,
    ): Boolean {
        val metadataFailure = MetadataParseFailureRule.inspectionFailure(failure)
        return recordFinding(
            IntegrityFinding(
                ruleIdentifier = MetadataParseFailureRule.identifier,
                severity = MetadataParseFailureRule.severity,
                explanation = metadataFailure.explanation,
                location = location.take(MAX_LOCATION_LENGTH),
                itemFingerprint = fingerprint,
                itemMetadata = buildMap {
                    material?.let { put("material", it.take(MAX_FIELD_LENGTH)) }
                    amount?.let { put("amount", it.toString()) }
                },
                evidence = metadataFailure.evidence.take(MAX_EVIDENCE_LENGTH),
            ),
            findings,
            identities,
        )
    }

    private fun recordFinding(
        finding: IntegrityFinding,
        findings: MutableList<IntegrityFinding>,
        identities: MutableSet<FindingIdentity>,
    ): Boolean {
        val bounded = finding.copy(
            ruleIdentifier = finding.ruleIdentifier.take(MAX_FIELD_LENGTH),
            explanation = finding.explanation.take(MAX_FIELD_LENGTH),
            location = finding.location.take(MAX_LOCATION_LENGTH),
            itemFingerprint = finding.itemFingerprint.take(MAX_FINGERPRINT_LENGTH),
            itemMetadata = finding.itemMetadata.entries
                .take(MAX_METADATA_FIELDS)
                .associate { (key, value) ->
                    key.take(MAX_FIELD_LENGTH) to value.take(MAX_FIELD_LENGTH)
                },
            evidence = finding.evidence.take(MAX_EVIDENCE_LENGTH),
        )
        val identity = FindingIdentity(
            ruleIdentifier = bounded.ruleIdentifier,
            location = bounded.location,
            itemFingerprint = bounded.itemFingerprint,
            evidence = bounded.evidence,
        )
        if (identity in identities) return true
        if (findings.size >= limits.maxFindings) return false
        identities += identity
        findings += bounded
        return true
    }

    private fun itemMetadata(
        context: ItemInspectionContext,
        amount: Int,
    ): Map<String, String> = mapOf(
        "material" to (context.materialIdentifier() ?: "unknown"),
        "amount" to amount.toString(),
    )

    private fun fingerprint(
        material: String,
        amount: Int,
        maxStackSize: Int,
    ): String {
        val canonical = "$material|amount=$amount|max_stack_size=$maxStackSize"
        val digest = MessageDigest
            .getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private data class ItemState(
        val material: Material?,
        val amount: Int,
        val maxStackSize: Int,
    )

    private data class PendingItem(
        val reference: InventoryItemReference,
        val depth: Int,
    )

    private data class FindingIdentity(
        val ruleIdentifier: String,
        val location: String,
        val itemFingerprint: String,
        val evidence: String,
    )

    private companion object {
        const val MAX_FIELD_LENGTH = 256
        const val MAX_LOCATION_LENGTH = 96
        const val MAX_FINGERPRINT_LENGTH = 64
        const val MAX_EVIDENCE_LENGTH = 256
        const val MAX_METADATA_FIELDS = 8
        val AIR_MATERIAL_NAMES = setOf("AIR", "CAVE_AIR", "VOID_AIR")
        val DEFAULT_RULES = listOf(
            InvalidMaterialRule,
            InvalidDurabilityRule,
            InvalidAttributeModifierRule,
            OutOfRangeStackSizeRule,
            OutOfRangeEnchantmentLevelRule,
        )
        val DEFAULT_POTION_RULES = listOf(
            InvalidPotionBaseTypeRule(),
            InvalidPotionEffectRule(),
            ExcessivePotionEffectRule(),
            IncompatiblePotionEffectsRule(emptyList()),
            InvalidPotionMaterialRule(),
        )
    }
}
