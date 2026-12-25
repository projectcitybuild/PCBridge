package com.projectcitybuild.pcbridge.features.cosmetics.ticking

import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import org.bukkit.Location
import org.bukkit.entity.Player

/**
 * One step of the [CosmeticTicker].
 */
class CosmeticFrame(
    val number: Long,
    val load: CosmeticLoad,
    val players: List<FramePlayer>,
) {
    /**
     * True one time in each [count] frames. Use this for work that does not need
     * to be smooth.
     */
    fun isEvery(count: Int) = number % count == 0L
}

/**
 * An online player in one frame. The handlers share it, thus the server
 * calculates each value a maximum of one time.
 */
class FramePlayer(
    val player: Player,
    val location: Location,
    val movement: Movement,
    audience: CosmeticAudience,
) {
    /**
     * The players who see the cosmetics, with the player. Empty if nobody must
     * see them.
     */
    val viewers: List<Player> by lazy(LazyThreadSafetyMode.NONE) { audience.viewersOf(player) }
}
