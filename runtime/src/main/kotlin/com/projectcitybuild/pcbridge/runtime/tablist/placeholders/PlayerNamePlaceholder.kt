package com.projectcitybuild.pcbridge.runtime.tablist.placeholders

import com.projectcitybuild.pcbridge.runtime.playername.PlayerNameStyler
import com.projectcitybuild.pcbridge.runtime.tablist.TabPlaceholder
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

class PlayerNamePlaceholder(
    stylers: () -> List<PlayerNameStyler> = { emptyList() },
) : TabPlaceholder {
    private val stylers by lazy(stylers)

    override val placeholder: String = "name"

    override suspend fun value(player: Player): Component =
        stylers.fold(player.displayName()) { name, styler -> styler.tabName(player, name) }
}
