package com.projectcitybuild.pcbridge.runtime.lifecycle

import org.bukkit.entity.Player

/**
 * Work that a feature does when a player joins, and that must not be lost if the
 * player joins while no engine is active in a hot reload. For example, a check
 * of the inventory.
 *
 * Bind implementations to this interface. The engine calls [onMissedJoin] on the
 * main thread, only for the players whose join no engine received. For work that
 * is necessary for all online players, use [OnlinePlayerResumeAction].
 */
fun interface MissedJoinAction {
    suspend fun onMissedJoin(player: Player)
}
