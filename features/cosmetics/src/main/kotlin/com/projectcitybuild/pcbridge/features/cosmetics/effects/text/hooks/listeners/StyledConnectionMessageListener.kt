package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.platform.paper.listeners.tracedSync
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * Replaces the usual join and leave messages.
 *
 * Runs after the listener that sets the usual message, and before the end of the
 * session, which has the loadout. If there is no message, a different listener
 * removed it to hide the player, thus this must not add one.
 */
class StyledConnectionMessageListener(
    private val wardrobe: Wardrobe,
) : Listener {
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlayerJoin(event: PlayerJoinEvent) = event.tracedSync(cosmeticsTracer, this::class.java) {
        val style = wardrobe.worn(event.player.uniqueId, TextSlots.JOIN_MESSAGE)
        if (style != null && event.joinMessage() != null) event.joinMessage(style.render(event.player.name))
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPlayerQuit(event: PlayerQuitEvent) = event.tracedSync(cosmeticsTracer, this::class.java) {
        val style = wardrobe.worn(event.player.uniqueId, TextSlots.LEAVE_MESSAGE)
        if (style != null && event.quitMessage() != null) event.quitMessage(style.render(event.player.name))
    }
}
