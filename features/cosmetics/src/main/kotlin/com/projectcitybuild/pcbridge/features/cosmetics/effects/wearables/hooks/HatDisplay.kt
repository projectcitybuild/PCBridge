package com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.HatStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.WearableSlots
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.ViewerSet
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

/**
 * Tells the clients of other players that the player wears a hat. The hat is not
 * an item in the game, thus nobody can take it.
 *
 * - The player does not see the hat, because the client would show it in the
 *   inventory.
 * - A real helmet has priority, because other players must see the armor.
 */
class HatDisplay(
    private val wardrobe: Wardrobe,
    private val makeItem: (HatStyle) -> ItemStack = { ItemStack(it.item) },
) : CosmeticTickHandler {
    private class ShownHat(
        val wearer: Player,
        val style: HatStyle,
    ) {
        val viewers = ViewerSet()
    }

    /** The key is the entity ID of the wearer. */
    private val shown = mutableMapOf<Int, ShownHat>()

    override fun tick(frame: CosmeticFrame) {
        if (!frame.isEvery(FRAMES)) return

        // The server can send the real equipment again, thus repeat the hats.
        if (frame.isEvery(REPEAT_FRAMES)) shown.values.forEach { it.sendHat(it.viewers.all) }
        frame.players.forEach(::update)

        // Nobody sees a player who left.
        shown.keys.retainAll(frame.players.map { it.player.entityId }.toSet())
    }

    override fun stop() {
        shown.values.forEach { it.sendRealHelmet(it.viewers.clear()) }
        shown.clear()
    }

    private fun update(framePlayer: FramePlayer) {
        val wearer = framePlayer.player
        val hasHelmet = wearer.inventory.helmet?.isEmpty == false
        val style = wardrobe.worn(wearer.uniqueId, WearableSlots.HAT)?.takeUnless { hasHelmet }

        val previous = shown[wearer.entityId]
        if (previous != null && previous.style !== style) {
            previous.sendRealHelmet(previous.viewers.clear())
            shown.remove(wearer.entityId)
        }
        if (style == null) return

        val hat = shown.getOrPut(wearer.entityId) { ShownHat(wearer, style) }
        val change = hat.viewers.update(framePlayer.viewers.filter { it != wearer })
        hat.sendHat(change.added)
        hat.sendRealHelmet(change.removed)
    }

    private fun ShownHat.sendHat(viewers: List<Player>) {
        if (viewers.isEmpty()) return
        val item = makeItem(style)
        viewers.forEach { it.sendEquipmentChange(wearer, EquipmentSlot.HEAD, item) }
    }

    private fun ShownHat.sendRealHelmet(viewers: List<Player>) =
        viewers.forEach { it.sendEquipmentChange(wearer, EquipmentSlot.HEAD, wearer.inventory.helmet) }

    private companion object {
        const val FRAMES = 5
        const val REPEAT_FRAMES = 100
    }
}
