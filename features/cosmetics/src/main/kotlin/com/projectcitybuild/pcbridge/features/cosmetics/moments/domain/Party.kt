package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.entity.Player

/**
 * Drops confetti around each player. Each player sees only their own confetti,
 * thus the work does not increase in a crowd.
 */
class Party : MomentShow {
    override fun play(viewers: List<Player>) = viewers.forEach { viewer ->
        val location = viewer.location.add(0.0, HEIGHT, 0.0)
        COLORS.forEach { color ->
            viewer.spawnParticle(Particle.DUST, location, COUNT, SPREAD, 0.6, SPREAD, 0.0, Particle.DustOptions(color, 1.4f))
        }
        viewer.spawnParticle(Particle.NOTE, location, 2, SPREAD, 0.4, SPREAD, 1.0)
    }

    private companion object {
        const val HEIGHT = 2.6
        const val SPREAD = 2.0
        const val COUNT = 6
        val COLORS = listOf(0xFF7B7B, 0xFFD166, 0x8CE99A, 0x7CC7FF).map(Color::fromRGB)
    }
}
