package com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks

import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.TeleportStyle
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import com.projectcitybuild.pcbridge.platform.paper.teleportation.TeleportObserver
import org.bukkit.Location
import org.bukkit.SoundCategory
import org.bukkit.entity.Player

/**
 * Shows an effect where a player leaves and where they arrive.
 */
class TeleportEffects(
    private val loadouts: Loadouts,
    private val audience: CosmeticAudience,
    private val show: (TeleportStyle, Location, List<Player>) -> Unit = ::showTeleport,
) : TeleportObserver {
    override fun onTeleported(
        player: Player,
        from: Location,
        to: Location,
    ) {
        val style = loadouts.worn(player.uniqueId, ParticleSlots.TELEPORT) ?: return
        listOf(from, to).forEach { location ->
            // The client of the player does not have the entities near the new
            // location yet, thus use the position and not the tracked players.
            val viewers = audience.viewersNear(player, location, ParticleEmitter.RANGE)
            if (viewers.isNotEmpty()) show(style, location, viewers)
        }
    }
}

private fun showTeleport(
    style: TeleportStyle,
    location: Location,
    viewers: List<Player>,
) {
    style.particle.show(location.clone().add(0.0, BODY_HEIGHT, 0.0), viewers)
    val sound = style.sound ?: return
    viewers.forEach { it.playSound(location, sound, SoundCategory.PLAYERS, VOLUME, style.pitch) }
}

private const val BODY_HEIGHT = 1.0
private const val VOLUME = 0.4f
