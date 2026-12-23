package com.projectcitybuild.pcbridge.features.nickname.domain.services

import com.projectcitybuild.pcbridge.runtime.tablist.TabRenderer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.entity.Player

/**
 * Shows a nickname in the places that use the display name of a player, such as
 * the chat and the tab list.
 */
class NicknameDisplay(
    private val tabRenderer: TabRenderer,
) {
    suspend fun apply(
        player: Player,
        nickname: String?,
    ) {
        // A nickname from Essentials can contain color codes.
        player.displayName(
            if (nickname.isNullOrBlank()) {
                Component.text(player.name)
            } else {
                LegacyComponentSerializer.legacySection().deserialize(nickname)
            },
        )
        tabRenderer.updatePlayerName(player)
    }
}
