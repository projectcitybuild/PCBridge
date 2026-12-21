package com.projectcitybuild.pcbridge.runtime.lifecycle

import org.bukkit.entity.Player

/**
 * Setup that a feature does when a player joins, and that the feature must
 * also do for the players who are online when an engine starts in a hot
 * reload. For example, a timer that ends a temporary permission.
 *
 * Bind implementations to this interface. The engine calls [resume] on the
 * main thread, after it continues the session of the player.
 *
 * Do not send join messages or announcements here: the player did not join
 * again.
 */
fun interface OnlinePlayerResumeAction {
    suspend fun resume(player: Player)
}
