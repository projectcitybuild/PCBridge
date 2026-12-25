package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import org.bukkit.Location

/**
 * Selects the locations of the fireworks. Players who are near each other share
 * a firework, thus a crowd does not cause more entities.
 */
object LaunchSites {
    private const val CELL_BLOCKS = 48

    /** The maximum number of fireworks at one time. */
    const val LIMIT = 10

    fun select(
        players: List<Location>,
        shuffle: (List<Location>) -> List<Location> = { it.shuffled() },
    ): List<Location> = shuffle(
        players.distinctBy { Triple(it.world, it.blockX.floorDiv(CELL_BLOCKS), it.blockZ.floorDiv(CELL_BLOCKS)) },
    ).take(LIMIT)
}
