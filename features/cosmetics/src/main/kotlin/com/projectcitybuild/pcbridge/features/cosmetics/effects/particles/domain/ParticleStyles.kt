package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain

import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.entity.Player
import kotlin.math.PI
import kotlin.math.abs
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
 * The positions around a player who stands at 0, 0, 0 and looks to positive Z.
 * Each shape has a maximum of 3 positions, because each position is one packet
 * for each viewer.
 *
 * The previews in PCB have the same shapes.
 *
 * @param turnsWithPlayer If the shape has a front and a back.
 */
enum class AuraShape(
    val turnsWithPlayer: Boolean = false,
) {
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

    /** Two points that draw the edges of two wings behind the back. */
    WINGS(turnsWithPlayer = true) {
        override fun points(angle: Double): List<Point> {
            val position = angle / PI % 1.0 * wingEdge.size
            val (fromX, fromY) = wingEdge[position.toInt()]
            val (toX, toY) = wingEdge[(position.toInt() + 1) % wingEdge.size]
            val part = position % 1.0
            val x = fromX + (toX - fromX) * part
            val y = fromY + (toY - fromY) * part
            return listOf(Point(x, y, WING_Z), Point(-x, y, WING_Z))
        }
    },

    /** Three points that draw a crown with five tips. */
    CROWN {
        override fun points(angle: Double) = List(3) {
            // At the usual speed, the points would come back to the same few positions
            val turn = angle * 1.3 + it * 2 * PI / 3
            circle(turn, radius = 0.33, height = HEAD_HEIGHT + 0.1 + abs(sin(turn * 2.5)) * 0.25)
        }
    },

    /** Three points that go up in a circle that becomes wider. */
    VORTEX {
        override fun points(angle: Double): List<Point> {
            val progress = angle / (2 * PI) % 1.0
            return List(3) { circle(angle * 2 + it * 2 * PI / 3, radius = 0.25 + progress * 0.75, height = progress * 2.1) }
        }
    },

    /** Three points that go away from the feet and turn. */
    SPIRAL {
        override fun points(angle: Double): List<Point> {
            val progress = angle / (2 * PI) % 1.0
            return List(3) { circle(angle / 2 + it * 2 * PI / 3, radius = 0.2 + progress * 1.2, height = 0.15) }
        }
    },

    /** Three points, each on its own tilted circle around the body. */
    ATOM {
        override fun points(angle: Double) = List(3) {
            val direction = it * 2 * PI / 3
            val turn = angle * 1.5 + direction
            val along = cos(turn) * ATOM_RADIUS
            val across = sin(turn) * ATOM_RADIUS
            Point(
                x = cos(direction) * along - sin(direction) * cos(ATOM_TILT) * across,
                y = 1.0 + sin(ATOM_TILT) * across,
                z = sin(direction) * along + cos(direction) * cos(ATOM_TILT) * across,
            )
        }
    },
    ;

    abstract fun points(angle: Double): List<Point>

    class Point(
        val x: Double,
        val y: Double,
        val z: Double,
    ) {
        /**
         * @param yaw The direction of the player, in degrees.
         */
        fun turned(yaw: Float): Point {
            val angle = Math.toRadians(yaw.toDouble())
            return Point(
                x = x * cos(angle) - z * sin(angle),
                y = y,
                z = x * sin(angle) + z * cos(angle),
            )
        }
    }

    protected companion object {
        const val HEAD_HEIGHT = 1.9
        const val WING_Z = -0.3
        const val ATOM_RADIUS = 0.95
        const val ATOM_TILT = PI / 3

        /** The distance from the middle of the back, and the height. */
        val wingEdge = listOf(
            0.15 to 1.3,
            0.5 to 1.75,
            1.15 to 2.0,
            1.1 to 1.5,
            0.8 to 1.1,
            0.5 to 0.75,
            0.15 to 1.0,
        )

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
