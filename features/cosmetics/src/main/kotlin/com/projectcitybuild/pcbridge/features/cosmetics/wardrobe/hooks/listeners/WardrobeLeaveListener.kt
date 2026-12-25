package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateDestroyedEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class WardrobeLeaveListener(
    private val wardrobe: Wardrobe,
) : Listener {
    @EventHandler
    suspend fun onPlayerStateDestroyed(event: PlayerStateDestroyedEvent) = event.traced(cosmeticsTracer, this::class.java) {
        wardrobe.onPlayerLeft(event.playerUUID)
    }
}
