package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe

/**
 * Shows the trail for the movement of each player, and the aura of players who
 * stand or walk.
 */
class MovementParticles(
    private val wardrobe: Wardrobe,
    private val emitter: ParticleEmitter,
) : CosmeticTickHandler {
    override fun tick(frame: CosmeticFrame) {
        if (frame.load == CosmeticLoad.PAUSED || frame.players.isEmpty()) return

        emitter.startFrame(frame.load)
        // Each frame starts with a different player. If not, the same players
        // would always be over the limit of a viewer in a crowd.
        val first = (frame.number % frame.players.size).toInt()
        frame.players.indices.forEach { index ->
            show(frame.players[(first + index) % frame.players.size], frame.number)
        }
    }

    private fun show(
        wearer: FramePlayer,
        frameNumber: Long,
    ) {
        val uuid = wearer.player.uniqueId
        val trailSlot = when (wearer.movement) {
            Movement.WALKING -> ParticleSlots.TRAIL
            Movement.FLYING -> ParticleSlots.FLIGHT_TRAIL
            Movement.GLIDING -> ParticleSlots.ELYTRA_TRAIL
            Movement.IDLE, Movement.OTHER -> null
        }
        trailSlot?.let { wardrobe.worn(uuid, it) }?.let { style ->
            emitter.emit(style, listOf(wearer.location.clone().add(0.0, TRAIL_HEIGHT, 0.0)), wearer.viewers)
        }

        if (wearer.movement != Movement.IDLE && wearer.movement != Movement.WALKING) return
        wardrobe.worn(uuid, ParticleSlots.AURA)?.let { style ->
            val locations = style.shape.points(angle = frameNumber * AURA_STEP).map { point ->
                wearer.location.clone().add(point.x, point.y, point.z)
            }
            emitter.emit(style.particle, locations, wearer.viewers)
        }
    }

    private companion object {
        const val TRAIL_HEIGHT = 0.15

        /** Radians in each frame. */
        const val AURA_STEP = 0.35
    }
}
