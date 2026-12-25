package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ArrowShape
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ArrowStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import org.bukkit.Location
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Player

/**
 * Shows a trail around the path of the arrows of players, and a burst where they
 * hit something.
 *
 * Use it only on the main thread.
 */
class ArrowTrails(
    private val loadouts: Loadouts,
    private val audience: CosmeticAudience,
    private val emitter: ParticleEmitter = ParticleEmitter(MAX_PACKETS),
) : CosmeticTickHandler {
    private class Flight(
        val arrow: AbstractArrow,
        val shooter: Player,
        val style: ArrowStyle,
        var position: Location,
        var travelled: Double = 0.0,
    )

    private val flights = mutableListOf<Flight>()

    fun onLaunched(
        arrow: AbstractArrow,
        shooter: Player,
    ) {
        val style = loadouts.worn(shooter.uniqueId, ParticleSlots.ARROW) ?: return
        flights.add(Flight(arrow, shooter, style, arrow.location))
    }

    override fun tick(frame: CosmeticFrame) {
        if (flights.isEmpty()) return

        emitter.startFrame(frame.load)
        flights.removeIf { flight ->
            val hasLanded = !flight.arrow.isValid || flight.arrow.isInBlock
            // An arrow that hit something also shows the last part of its path
            advance(flight, hasLanded, isShown = frame.load != CosmeticLoad.PAUSED)
            hasLanded
        }
    }

    override fun stop() = flights.clear()

    private fun advance(
        flight: Flight,
        hasLanded: Boolean,
        isShown: Boolean,
    ) {
        val from = flight.position
        val to = flight.arrow.location
        val travelled = flight.travelled
        flight.position = to
        // A portal moves the arrow to a different world
        if (from.world != to.world) return

        val path = to.toVector().subtract(from.toVector())
        flight.travelled += path.length()
        // A different plugin can remove an arrow before it flies
        if (!isShown || flight.travelled == 0.0) return

        // The arrow can be far from the shooter, thus use its position
        val viewers = audience.viewersNear(flight.shooter, to, ParticleEmitter.RANGE)
        if (viewers.isEmpty()) return
        val style = flight.style
        if (flight.travelled > travelled) {
            emitter.emit(style.particle, style.shape.points(path, travelled).map { from.clone().add(it) }, viewers)
        }
        if (hasLanded) {
            // Before the surface, because particles in a block are not visible
            val back = path.clone().multiply(IMPACT_DISTANCE / path.length().coerceAtLeast(IMPACT_DISTANCE))
            emitter.emit(style.impact, listOf(to.clone().subtract(back)), viewers)
        }
    }

    companion object {
        /** All the arrows of a crossbow with Multishot, and their bursts. */
        const val MAX_PACKETS = 3 * (ArrowShape.MAX_POINTS + 1)

        /** Blocks between a burst and the end of the path. */
        private const val IMPACT_DISTANCE = 0.25
    }
}
