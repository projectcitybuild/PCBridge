package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.projectcitybuild.pcbridge.core.observability.logging.log
import org.bukkit.Material

/**
 * All cosmetics that this version can show.
 *
 * It is empty until [update] gets the definitions of PCB.
 *
 * @param slots In the order of the menu.
 */
class CosmeticCatalogue(
    val slots: List<CosmeticSlot<*>>,
    private val isItem: (Material) -> Boolean = { it.isItem && !it.isAir },
) {
    /**
     * The cosmetics at one time. An update makes a new object, thus a reader can
     * keep results until the object is different.
     */
    class Snapshot internal constructor(
        internal val definitions: List<CosmeticDefinition>,
        /** In the order of the menu. */
        val all: List<Cosmetic<*>>,
    ) {
        private val byId = all.associateBy { it.id }

        fun find(id: String): Cosmetic<*>? = byId[id]
    }

    private val slotsByName = slots.associateBy { it.name }

    @Volatile
    var current = Snapshot(emptyList(), emptyList())
        private set

    fun findSlot(name: String): CosmeticSlot<*>? = slotsByName[name]

    fun find(id: String): Cosmetic<*>? = current.find(id)

    /**
     * Replaces all cosmetics. Ignores a definition that this version cannot show,
     * because PCB can have cosmetics for a newer version. Do not call this at the
     * same time from two places.
     *
     * @return false if the definitions are the same as before.
     */
    suspend fun update(definitions: List<CosmeticDefinition>): Boolean {
        val previous = current
        if (definitions == previous.definitions) return false

        val cosmetics = definitions.distinctBy { it.id }.mapNotNull { definition ->
            // The effects restart if the style is a new object
            previous.find(definition.id)?.takeIf { it.definition == definition } ?: read(definition)
        }
        current = Snapshot(definitions, cosmetics)
        log.info { "Loaded ${cosmetics.size} of ${definitions.size} cosmetics" }
        return true
    }

    private suspend fun read(definition: CosmeticDefinition): Cosmetic<*>? = try {
        require(ID_FORMAT.matches(definition.id)) { "The ID is incorrect" }
        require(definition.schemaVersion == SCHEMA_VERSION) { "The schema version is ${definition.schemaVersion}" }
        val slot = requireNotNull(findSlot(definition.id.substringBefore('.'))) { "The slot is unknown" }
        slot.make(definition, CosmeticSettingsReader(definition.settings, isItem))
    } catch (e: Exception) {
        // Gson has a different exception for each incorrect type
        log.warn { "Cannot show the cosmetic ${definition.id}: ${e.message}" }
        null
    }

    private companion object {
        const val SCHEMA_VERSION = 1
        val ID_FORMAT = Regex("[a-z][a-z0-9_]{0,29}\\.[a-z0-9][a-z0-9_]{0,59}")
    }
}
