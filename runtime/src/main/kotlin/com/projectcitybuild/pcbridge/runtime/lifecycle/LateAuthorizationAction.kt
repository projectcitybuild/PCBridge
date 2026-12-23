package com.projectcitybuild.pcbridge.runtime.lifecycle

import org.bukkit.entity.Player

/**
 * Work that a feature does when a player joins, and that needs the session of
 * the player. For example, a permission that PCB gave to the player.
 *
 * After a hot reload, a player can join without a session. The engine then
 * authorizes the player again, but the join listeners already ran without the
 * session.
 *
 * Bind implementations to this interface. The engine calls [onLateAuthorization]
 * on the main thread, after such a player has a session.
 */
fun interface LateAuthorizationAction {
    suspend fun onLateAuthorization(player: Player)
}
