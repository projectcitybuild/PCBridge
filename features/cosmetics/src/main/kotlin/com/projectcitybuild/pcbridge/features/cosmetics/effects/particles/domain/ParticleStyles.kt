package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain

import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.entity.Player
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * @param data The data that [particle] needs, for example a color.
 * @param spread How far the particles can be from the position, in blocks.
 */
class ParticleStyle(
    val particle: Particle,
    val data: Any? = null,
    val count: Int = 1,
    val spread: Double = 0.0,
    val speed: Double = 0.0,
) {
    init {
        val dataType = particle.dataType
        val isCorrect = if (dataType == Void::class.java) data == null else dataType.isInstance(data)
        require(isCorrect) { "$particle needs data of the type $dataType" }
    }

    fun copy(
        count: Int,
        spread: Double,
        speed: Double = this.speed,
    ) = ParticleStyle(particle, data, count, spread, speed)

    fun show(
        location: Location,
        viewers: List<Player>,
    ) {
        // Without viewers, Paper would show it to all players.
        if (viewers.isEmpty()) return
        particle.builder()
            .location(location)
            .offset(spread, spread, spread)
            .count(count)
            .extra(speed)
            .data(data)
            .force(false)
            .receivers(viewers)
            .spawn()
    }

    companion object {
        fun dust(
            color: Int,
            count: Int = 1,
            spread: Double = 0.0,
        ) = ParticleStyle(Particle.DUST, Particle.DustOptions(Color.fromRGB(color), 1f), count, spread)

        fun fadingDust(
            from: Int,
            to: Int,
            count: Int = 1,
            spread: Double = 0.0,
        ) = ParticleStyle(
            particle = Particle.DUST_COLOR_TRANSITION,
            data = Particle.DustTransition(Color.fromRGB(from), Color.fromRGB(to), 1f),
            count = count,
            spread = spread,
        )
    }
}

class AuraStyle(
    val particle: ParticleStyle,
    val shape: AuraShape,
)

/**
 * The positions around a player who stands at 0, 0, 0. Each shape has a maximum
 * of 3 positions, because each position is one packet for each viewer.
 */
enum class AuraShape {
    /** Two points that turn around the feet. */
    RING {
        override fun points(angle: Double) = opposite(angle, radius = 0.9, height = 0.15)
    },

    /** Two points that go up around the body. */
    HELIX {
        override fun points(angle: Double) = opposite(angle, radius = 0.8, height = angle / (2 * PI) % 1.0 * HEAD_HEIGHT)
    },

    /** Three points in a circle above the head. */
    HALO {
        override fun points(angle: Double) = List(3) { circle(angle + it * 2 * PI / 3, radius = 0.35, height = HEAD_HEIGHT + 0.2) }
    },

    /** One point that turns around the body and changes its height. */
    ORBIT {
        override fun points(angle: Double) = listOf(circle(angle, radius = 1.0, height = 1.1 + sin(angle / 2) * 0.5))
    },
    ;

    abstract fun points(angle: Double): List<Point>

    class Point(
        val x: Double,
        val y: Double,
        val z: Double,
    )

    protected companion object {
        const val HEAD_HEIGHT = 1.9

        fun circle(
            angle: Double,
            radius: Double,
            height: Double,
        ) = Point(cos(angle) * radius, height, sin(angle) * radius)

        fun opposite(
            angle: Double,
            radius: Double,
            height: Double,
        ) = listOf(circle(angle, radius, height), circle(angle + PI, radius, height))
    }
}

/**
 * @param sound The sound at the two locations, or null for no sound.
 */
class TeleportStyle(
    val particle: ParticleStyle,
    val sound: String? = null,
    val pitch: Float = 1f,
)
