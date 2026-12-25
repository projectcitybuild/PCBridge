package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSettingsReader
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import org.bukkit.Particle

object ParticleSlots {
    val TRAIL = trail("trail", "Walking trail")
    val FLIGHT_TRAIL = trail("flight_trail", "Flying trail")
    val ELYTRA_TRAIL = trail("elytra_trail", "Elytra trail")
    val ARROW = CosmeticSlot("arrow", "Arrow effect") {
        ArrowStyle(
            particle = it.group("particle").particles(maxCount = 8, maxSpread = 1.0, maxSpeed = 0.5),
            shape = it.choice("shape", arrowShapes),
            impact = it.group("impact").particles(maxCount = 40, maxSpread = 1.0, maxSpeed = 1.0),
        )
    }
    val AURA = CosmeticSlot("aura", "Aura") {
        AuraStyle(particle = it.group("particle").auraParticle(), shape = it.choice("shape", shapes))
    }
    val TELEPORT = CosmeticSlot("teleport", "Teleport effect") {
        TeleportStyle(
            particle = it.group("particle").particles(maxCount = 60, maxSpread = 2.0, maxSpeed = 1.0),
            sound = if (it.has("sound")) it.resource("sound") else null,
            pitch = if (it.has("sound_pitch")) it.number("sound_pitch", 0.5..2.0).toFloat() else 1f,
        )
    }

    val all = listOf(TRAIL, FLIGHT_TRAIL, ELYTRA_TRAIL, ARROW, AURA, TELEPORT)

    private val arrowShapes get() = ArrowShape.entries.associateBy { it.name.lowercase() }
    private val shapes get() = AuraShape.entries.associateBy { it.name.lowercase() }

    private fun trail(
        name: String,
        displayName: String,
    ) = CosmeticSlot(name, displayName) {
        it.group("particle").particles(maxCount = 8, maxSpread = 1.0, maxSpeed = 0.5)
    }

    private fun CosmeticSettingsReader.particles(
        maxCount: Int,
        maxSpread: Double,
        maxSpeed: Double,
    ) = particle().copy(
        count = integer("count", 1..maxCount),
        spread = number("spread", 0.0..maxSpread),
        speed = number("speed", 0.0..maxSpeed),
    )

    /**
     * The speed also selects the color of notes. Without speed, all notes are green.
     */
    private fun CosmeticSettingsReader.auraParticle() = particle().copy(
        count = 1,
        spread = 0.0,
        speed = if (has("speed")) number("speed", 0.0..1.0) else 0.0,
    )

    /**
     * [ParticleStyle] refuses a particle that needs data which PCB does not send.
     */
    private fun CosmeticSettingsReader.particle(): ParticleStyle {
        val particle = choice("type", Particle.entries.associateBy { it.name.lowercase() })
        if (particle != Particle.DUST) return ParticleStyle(particle)

        val colors = colors("colors", max = 2)
        return if (colors.size == 1) {
            ParticleStyle.dust(colors.single())
        } else {
            ParticleStyle.fadingDust(from = colors.first(), to = colors.last())
        }
    }
}
