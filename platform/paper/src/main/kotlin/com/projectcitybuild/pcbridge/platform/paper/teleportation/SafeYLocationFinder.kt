package com.projectcitybuild.pcbridge.platform.paper.teleportation

import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import kotlin.math.floor

/**
 * Finds a height at which a player can safely land.
 *
 * - In a world with a sky, only the surface is safe. A column whose surface is
 *   not safe has no result, because the next floor below is a cave.
 * - The nether has a roof, thus each floor below the roof can be a result.
 */
class SafeYLocationFinder {
    fun findY(
        world: World,
        x: Int,
        z: Int,
    ): Int? = findY(
        world = world,
        x = x,
        z = z,
        classify = ::landingTypeOf,
    )

    /**
     * Finds the nearest height at or above [y] at which the player is not in a
     * solid block. Gets [y] if there is no such height.
     *
     * This does not search for a floor, thus a player who flies stays in the air.
     */
    fun findYAboveTerrain(
        world: World,
        x: Int,
        y: Double,
        z: Int,
    ): Double {
        // Do not move the player through the roof of the nether
        val ceiling = minOf(world.maxHeight, world.logicalHeight)
        val feetY = floor(y).toInt()
        if (feetY !in world.minHeight until ceiling) return y

        fun isClear(blockY: Int) = world.getBlockAt(x, blockY, z).isPassable

        if (isClear(feetY) && isClear(feetY + 1)) return y
        return (feetY + 1 until ceiling - 1)
            .firstOrNull { isClear(it) && isClear(it + 1) }
            ?.toDouble()
            ?: y
    }

    internal fun findY(
        world: World,
        x: Int,
        z: Int,
        classify: (Block) -> LandingType,
    ): Int? = teleporterTracer.traceSync("SafeYLocationFinder.findY") { span ->
        val startedAtNanos = System.nanoTime()
        var blockLookups = 0L
        var outcome = "error"

        try {
            if (!world.isChunkLoaded(x shr 4, z shr 4)) {
                outcome = "chunk_unloaded"
                return@traceSync null
            }

            val hasRoof = world.environment == World.Environment.NETHER
            val highestY = if (hasRoof) {
                // The world continues above the bedrock roof, thus maxHeight
                // is higher than the roof. logicalHeight is the roof.
                world.logicalHeight - 32
            } else {
                world.maxHeight - 3
            }.coerceAtLeast(world.minHeight)

            fun landingTypeAt(y: Int): LandingType {
                blockLookups++
                return classify(world.getBlockAt(x, y, z))
            }

            var headroom = landingTypeAt(highestY + 2)
            var above = landingTypeAt(highestY + 1)
            for (y in highestY downTo world.minHeight) {
                val floor = landingTypeAt(y)
                val hasSpace = above == LandingType.CLEAR && headroom == LandingType.CLEAR
                if (floor == LandingType.FLOOR && hasSpace) {
                    outcome = "found"
                    return@traceSync y + 1
                }
                if (floor != LandingType.CLEAR && !hasRoof) {
                    outcome = "unsafe_surface"
                    return@traceSync null
                }
                headroom = above
                above = floor
            }

            outcome = "not_found"
            null
        } finally {
            span.setAttribute("safe_y.search_duration_ns", System.nanoTime() - startedAtNanos)
            span.setAttribute("safe_y.block_lookups", blockLookups)
            span.setAttribute("safe_y.outcome", outcome)
            span.setAttribute("safe_y.failed", outcome != "found")
        }
    }
}

internal enum class LandingType {
    /** A player can be in the block without damage, for example air or short grass. */
    CLEAR,

    /** A player can stand on the block. */
    FLOOR,

    /** A player must not be in the block or stand on it. */
    HAZARD,
}

/** True if a player must not be in the block or stand on it. */
fun Block.isTeleportHazard(): Boolean = landingTypeOf(this) == LandingType.HAZARD

internal fun landingTypeOf(block: Block): LandingType = when {
    block.type in hazardousMaterials -> LandingType.HAZARD
    block.isPassable -> LandingType.CLEAR
    else -> LandingType.FLOOR
}

private val hazardousMaterials = setOf(
    // Liquids, and the plants that are always in water
    Material.LAVA,
    Material.WATER,
    Material.BUBBLE_COLUMN,
    Material.KELP,
    Material.KELP_PLANT,
    Material.SEAGRASS,
    Material.TALL_SEAGRASS,
    // Blocks that cause damage to a player in them, or hold or move the player
    Material.FIRE,
    Material.SOUL_FIRE,
    Material.POWDER_SNOW,
    Material.COBWEB,
    Material.SWEET_BERRY_BUSH,
    Material.WITHER_ROSE,
    Material.NETHER_PORTAL,
    Material.END_PORTAL,
    Material.END_GATEWAY,
    // Blocks that cause damage to a player who touches them
    Material.CACTUS,
    Material.MAGMA_BLOCK,
    Material.CAMPFIRE,
    Material.SOUL_CAMPFIRE,
    Material.POINTED_DRIPSTONE,
)
