package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.runtime.chat.ChatIconStyler
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player

/**
 * Replaces the badge icon. The icon color applies to the icon that the player
 * wears, or to the badge icon if they wear none.
 */
class CosmeticChatIconStyler(
    private val loadouts: Loadouts,
) : ChatIconStyler {
    override fun chatIcon(
        player: Player,
        icon: Component,
    ): Component? {
        val worn = loadouts.worn(player.uniqueId, TextSlots.CHAT_ICON)
        val color = loadouts.worn(player.uniqueId, TextSlots.CHAT_ICON_COLOR) ?: return worn
        return Component.text(PlainTextComponentSerializer.plainText().serialize(worn ?: icon), color)
    }
}
