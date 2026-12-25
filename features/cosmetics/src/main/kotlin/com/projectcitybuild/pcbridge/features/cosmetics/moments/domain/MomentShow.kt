package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import org.bukkit.entity.Player

/**
 * The effects of a [Moment].
 */
fun interface MomentShow {
    /**
     * Runs on the main thread, approximately one time in each second.
     *
     * @param viewers The players who want to see effects.
     */
    fun play(viewers: List<Player>)
}
