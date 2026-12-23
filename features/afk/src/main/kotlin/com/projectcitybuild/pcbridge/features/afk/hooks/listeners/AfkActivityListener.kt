package com.projectcitybuild.pcbridge.features.afk.hooks.listeners

import com.projectcitybuild.pcbridge.features.afk.domain.services.AfkService
import io.papermc.paper.event.player.AsyncChatEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerInputEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent

class AfkActivityListener(
    private val afkService: AfkService,
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerJoin(event: PlayerJoinEvent) = afkService.recordTime(event.player.uniqueId)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) = afkService.forget(event.player.uniqueId)

    /**
     * Only a change of direction counts, because water or a minecart can move a
     * player who is away.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onPlayerMove(event: PlayerMoveEvent) {
        if (event.hasChangedOrientation()) {
            afkService.onActivity(event.player)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    suspend fun onPlayerInput(event: PlayerInputEvent) = afkService.onActivity(event.player)

    // Paper cancels a click on air, thus do not ignore cancelled events
    @EventHandler(priority = EventPriority.MONITOR)
    suspend fun onPlayerInteract(event: PlayerInteractEvent) = afkService.onActivity(event.player)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onPlayerChat(event: AsyncChatEvent) = afkService.onActivity(event.player)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onPlayerCommand(event: PlayerCommandPreprocessEvent) {
        val name = event.message.removePrefix("/").substringBefore(' ').substringAfter(':')
        // /afk toggles the state itself
        if (!name.equals("afk", ignoreCase = true)) {
            afkService.onActivity(event.player)
        }
    }
}
