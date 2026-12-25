package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.ColorStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TabNameStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.runtime.playername.DisplayNameRenderer
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import org.bukkit.entity.Player

/**
 * Renders the name of a player again when the style of the name changes.
 *
 * A style can change for many reasons: the player changes the loadout, a
 * purchase expires, or PCB sends a refund. Thus this compares the styles and does
 * not listen to each event.
 */
class NameStyleUpdater(
    private val wardrobe: Wardrobe,
    private val session: SessionStore,
    private val renderer: DisplayNameRenderer,
    private val launch: (suspend () -> Unit) -> Unit,
) : CosmeticTickHandler {
    private data class Shown(
        val nameColor: ColorStyle?,
        val tabName: TabNameStyle?,
    )

    /** The key is the entity ID, thus a new connection starts without a style. */
    private var shown: Map<Int, Shown> = emptyMap()

    override fun tick(frame: CosmeticFrame) {
        if (!frame.isEvery(FRAMES)) return

        val previous = shown
        shown = frame.players.associate { it.player.entityId to stylesOf(it.player) }
        frame.players.map { it.player }.forEach { player ->
            val current = shown.getValue(player.entityId)
            if (current == (previous[player.entityId] ?: NONE)) return@forEach

            val nickname = session.state.players[player.uniqueId]?.syncedValue?.player?.nickname
            launch { renderer.render(player, nickname) }
        }
    }

    private fun stylesOf(player: Player) = Shown(
        nameColor = wardrobe.worn(player.uniqueId, TextSlots.NAME_COLOR),
        tabName = wardrobe.worn(player.uniqueId, TextSlots.TAB_NAME),
    )

    private companion object {
        const val FRAMES = 5
        val NONE = Shown(nameColor = null, tabName = null)
    }
}
