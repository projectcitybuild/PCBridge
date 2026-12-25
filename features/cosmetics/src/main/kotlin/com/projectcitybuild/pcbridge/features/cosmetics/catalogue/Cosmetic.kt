package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import net.kyori.adventure.text.Component

/**
 * A place for one cosmetic, for example a trail or a pet. A player can wear one
 * cosmetic in each slot.
 *
 * PCB defines the cosmetics. A slot reads their settings, and the code that shows
 * the slot uses the result.
 *
 * @param S The data that is necessary to show a cosmetic, for example the
 * particle of a trail.
 * @param name PCB has the same names.
 * @param displayName The name in the wardrobe menu.
 * @param preview Shows how a text style looks. Null if a text cannot show it.
 * @param read Makes the style. It must refuse settings that cannot be shown,
 * because an error at a later time stops the effects of all players.
 */
class CosmeticSlot<S : Any>(
    val name: String,
    val displayName: String,
    private val preview: (S) -> Component? = { null },
    private val read: (CosmeticSettingsReader) -> S,
) {
    internal fun make(
        definition: CosmeticDefinition,
        settings: CosmeticSettingsReader,
    ): Cosmetic<S> {
        val style = read(settings)
        return Cosmetic(slot = this, definition = definition, style = style, preview = preview(style))
    }

    override fun toString() = name
}

/**
 * An item that players can own and wear.
 */
class Cosmetic<S : Any>(
    val slot: CosmeticSlot<S>,
    internal val definition: CosmeticDefinition,
    val style: S,
    val preview: Component?,
) {
    /** For example, `trail.flame`. */
    val id get() = definition.id

    val displayName get() = definition.name

    override fun toString() = id
}
