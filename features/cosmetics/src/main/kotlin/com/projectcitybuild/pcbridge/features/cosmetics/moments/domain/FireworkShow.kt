package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import org.bukkit.Color
import org.bukkit.FireworkEffect
import org.bukkit.Location
import org.bukkit.entity.Firework
import org.bukkit.entity.Player
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Launches fireworks near the players.
 */
class FireworkShow(
    private val entities: CosmeticEntities,
) : MomentShow {
    override fun play(viewers: List<Player>) {
        LaunchSites.select(viewers.map { it.location }).forEach { site ->
            val location = launchLocation(site) ?: return@forEach
            val nearby = viewers.filter { it.world == site.world && it.location.distanceSquared(site) <= RANGE * RANGE }
            entities.spawn(location, Firework::class.java, ::configure)?.showTo(nearby)
        }
    }

    /**
     * Gets a location above the blocks, thus the firework does not explode in a
     * building.
     */
    private fun launchLocation(site: Location): Location? {
        val world = site.world
        val angle = Random.nextDouble(2 * PI)
        val distance = Random.nextDouble(8.0, 20.0)
        val location = site.clone().add(cos(angle) * distance, 0.0, sin(angle) * distance)
        if (!world.isChunkLoaded(location.blockX shr 4, location.blockZ shr 4)) return null

        location.y = maxOf(site.y, world.getHighestBlockYAt(location) + 1.0) + 2
        return location.takeIf { it.y < world.maxHeight }
    }

    private fun configure(firework: Firework) {
        val meta = firework.fireworkMeta
        meta.power = 1
        meta.addEffect(
            FireworkEffect.builder()
                .with(SHAPES.random())
                .withColor(COLORS.shuffled().take(2))
                .withFade(COLORS.random())
                .trail(Random.nextBoolean())
                .flicker(Random.nextBoolean())
                .build(),
        )
        firework.fireworkMeta = meta
    }

    private companion object {
        const val RANGE = 96.0
        val SHAPES = listOf(
            FireworkEffect.Type.BALL,
            FireworkEffect.Type.BALL_LARGE,
            FireworkEffect.Type.BURST,
            FireworkEffect.Type.STAR,
        )
        val COLORS = listOf(0xFF7B7B, 0xFFD166, 0x8CE99A, 0x7CC7FF, 0xC79BFF, 0xFFFFFF).map(Color::fromRGB)
    }
}
