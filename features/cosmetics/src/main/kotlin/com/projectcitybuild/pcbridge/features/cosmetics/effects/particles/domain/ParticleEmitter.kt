package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain

import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import org.bukkit.Location
import org.bukkit.entity.Player

/**
 * Sends particles, but not more than a limit for each viewer in each frame. Thus
 * a crowd cannot cause lag for the players in it: the work increases with the
 * number of players, and not with the number of pairs of players.
 *
 * @param maxPackets The limit for each viewer in each frame.
 */
class ParticleEmitter(
    private val maxPackets: Int = LIMIT,
    private val show: (ParticleStyle, Location, List<Player>) -> Unit = { style, location, viewers -> style.show(location, viewers) },
) {
    private val sent = mutableMapOf<Int, Int>()
    private var limit = 0

    fun startFrame(load: CosmeticLoad) {
        sent.clear()
        limit = when (load) {
            CosmeticLoad.FULL -> maxPackets
            CosmeticLoad.REDUCED -> maxPackets / 3
            CosmeticLoad.PAUSED -> 0
        }
    }

    /**
     * Shows a particle at each location. A viewer sees all of them or none.
     */
    fun emit(
        style: ParticleStyle,
        locations: List<Location>,
        viewers: List<Player>,
    ) {
        val origin = locations.firstOrNull() ?: return
        val receivers = viewers.filter { viewer ->
            val total = (sent[viewer.entityId] ?: 0) + locations.size
            val isPermitted = total <= limit && viewer.isNear(origin)
            if (isPermitted) sent[viewer.entityId] = total
            isPermitted
        }
        if (receivers.isEmpty()) return
        locations.forEach { show(style, it, receivers) }
    }

    private fun Player.isNear(origin: Location): Boolean {
        val own = location
        return own.world == origin.world && own.distanceSquared(origin) <= RANGE * RANGE
    }

    internal companion object {
        /** The usual number of packets for each viewer in each frame. */
        const val LIMIT = 30

        /** The client does not show particles that are farther away. */
        const val RANGE = 32.0
    }
}
