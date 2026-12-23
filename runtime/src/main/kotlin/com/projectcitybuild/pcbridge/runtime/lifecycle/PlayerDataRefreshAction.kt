package com.projectcitybuild.pcbridge.runtime.lifecycle

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import org.bukkit.entity.Player

/**
 * Work that a feature must do when the engine gets the data of an online player
 * from PCB again. The engine does this after a hot reload, because it cannot
 * receive webhooks from PCB during the swap. For example, a ban that PCB sent in
 * that time.
 *
 * Bind implementations to this interface. The engine calls [onRefreshed] on the
 * main thread.
 */
fun interface PlayerDataRefreshAction {
    suspend fun onRefreshed(
        player: Player,
        authorization: MinecraftConnectionAuthData,
    )
}
