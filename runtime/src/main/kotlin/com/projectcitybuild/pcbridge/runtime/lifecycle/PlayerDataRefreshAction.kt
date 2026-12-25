package com.projectcitybuild.pcbridge.runtime.lifecycle

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import org.bukkit.entity.Player

/**
 * Work that a feature must do when the engine gets the data of an online player
 * from PCB again, because the data changed or a player used `/sync`. For
 * example, the data can contain a new ban.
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
