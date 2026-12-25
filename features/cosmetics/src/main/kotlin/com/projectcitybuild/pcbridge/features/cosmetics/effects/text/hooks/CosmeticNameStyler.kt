package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.runtime.playername.PlayerNameStyler
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player

/**
 * Replaces the colors of the name, but keeps its letters. A tab list style has
 * priority over the name color in the tab list.
 */
class CosmeticNameStyler(
    private val wardrobe: Wardrobe,
) : PlayerNameStyler {
    override fun displayName(
        player: Player,
        name: Component,
    ): Component {
        val style = wardrobe.worn(player.uniqueId, TextSlots.NAME_COLOR) ?: return name
        return style.apply(Component.text(name.plainText()))
    }

    override fun tabName(
        player: Player,
        name: Component,
    ): Component {
        val style = wardrobe.worn(player.uniqueId, TextSlots.TAB_NAME) ?: return name
        return style.apply(name.plainText())
    }

    private fun Component.plainText() = PlainTextComponentSerializer.plainText().serialize(this)
}
