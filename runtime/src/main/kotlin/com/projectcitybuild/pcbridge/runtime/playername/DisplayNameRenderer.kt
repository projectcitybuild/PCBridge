package com.projectcitybuild.pcbridge.runtime.playername

import com.projectcitybuild.pcbridge.runtime.tablist.TabRenderer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.entity.Player

/**
 * Shows the nickname and the name style of a player in the places that use the
 * display name, such as the chat and the tab list.
 */
class DisplayNameRenderer(
    private val tabRenderer: TabRenderer,
    stylers: () -> List<PlayerNameStyler> = { emptyList() },
) {
    private val stylers by lazy(stylers)

    /**
     * @param nickname The nickname, or null to show the Minecraft name.
     */
    suspend fun render(
        player: Player,
        nickname: String?,
    ) {
        // A nickname from Essentials can contain color codes.
        val name: Component = if (nickname.isNullOrBlank()) {
            Component.text(player.name)
        } else {
            LegacyComponentSerializer.legacySection().deserialize(nickname)
        }
        player.displayName(stylers.fold(name) { styled, styler -> styler.displayName(player, styled) })
        tabRenderer.updatePlayerName(player)
    }
}
