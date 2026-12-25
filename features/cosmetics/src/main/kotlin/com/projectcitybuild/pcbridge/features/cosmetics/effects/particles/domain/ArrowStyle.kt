package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain

import org.bukkit.util.Vector
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * @param impact Shows one time, where the arrow hits something.
 */
class ArrowStyle(
    val particle: ParticleStyle,
    val shape: ArrowShape,
    val impact: ParticleStyle,
)

/**
 * The positions around the path of an arrow. The previews in PCB have the same
 * shapes.
 *
 * @param spacing The distance between two steps along the path, in blocks.
 */
enum class ArrowShape(
    private val spacing: Double,
) {
    /** Points on the path. */
    LINE(spacing = 0.5) {
        override fun around(distance: Double) = listOf(0.0 to 0.0)
    },

    /** One point that turns around the path. */
    SPIRAL(spacing = 0.45) {
        override fun around(distance: Double) = circle(count = 1, radius = 0.35, angle = distance * TURN)
    },

    /** Two points that turn around the path, opposite each other. */
    HELIX(spacing = 0.9) {
        override fun around(distance: Double) = circle(count = 2, radius = 0.35, angle = distance * TURN)
    },

    /** Rings that the arrow flies through. */
    RINGS(spacing = 2.0) {
        override fun around(distance: Double) = circle(count = 5, radius = 0.6, angle = 0.0)
    },
    ;

    /**
     * The positions of one step, to the side of the path and up from it.
     */
    protected abstract fun around(distance: Double): List<Pair<Double, Double>>

    /**
     * Gets the positions for a part of the path, relative to the start of the part.
     *
     * @param path The direction and the length of the part. Must not be zero.
     * @param travelled The length of the path before this part. With it, the shape
     * continues from one part to the next.
     */
    fun points(
        path: Vector,
        travelled: Double,
    ): List<Vector> {
        val length = path.length()
        val direction = path.clone().multiply(1 / length)
        // An arrow that flies straight up or down has no side
        val side = if (abs(direction.y) > 0.999) Vector(1, 0, 0) else direction.getCrossProduct(Vector(0, 1, 0)).normalize()
        val up = side.getCrossProduct(direction)

        val first = floor(travelled / spacing).toInt() + 1
        val last = floor((travelled + length) / spacing).toInt()
        val steps = (first..last).toList().takeLast(MAX_POINTS / around(0.0).size)
        return steps.flatMap { step ->
            val distance = step * spacing
            around(distance).map { (toSide, toUp) ->
                direction.clone().multiply(distance - travelled)
                    .add(side.clone().multiply(toSide))
                    .add(up.clone().multiply(toUp))
            }
        }
    }

    companion object {
        /**
         * The maximum for one part of the path, because each point is one packet for
         * each viewer. An arrow at full speed flies approximately 6 blocks in each
         * frame, and does not reach it.
         */
        const val MAX_POINTS = 20

        /** Radians for each block. */
        private const val TURN = 1.2

        private fun circle(
            count: Int,
            radius: Double,
            angle: Double,
        ) = List(count) { index ->
            val turn = angle + index * 2 * PI / count
            cos(turn) * radius to sin(turn) * radius
        }
    }
}
