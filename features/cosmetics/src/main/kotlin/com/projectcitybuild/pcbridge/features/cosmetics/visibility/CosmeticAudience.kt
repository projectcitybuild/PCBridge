package com.projectcitybuild.pcbridge.features.cosmetics.visibility

import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player

/**
 * Decides who sees the cosmetics of a player. All features must use this class,
 * because a cosmetic must not show the position of a player who is hidden.
 *
 * Use it only on the main thread.
 */
class CosmeticAudience(
    private val settings: CosmeticSettings,
) {
    /**
     * False if the player has no visible body, thus nobody sees the cosmetics.
     */
    fun isShown(wearer: Player): Boolean = wearer.isOnline && !wearer.isDead && !wearer.isInvisible && wearer.gameMode != GameMode.SPECTATOR

    /**
     * Gets the players who see [wearer], and [wearer].
     */
    fun viewersOf(wearer: Player): List<Player> {
        if (!isShown(wearer)) return emptyList()
        return wearer.trackedBy.filter { it != wearer && canSee(it, wearer) } + wearer
    }

    /**
     * Gets the players near [location] who see the cosmetics of [wearer]. Use
     * this if [wearer] is possibly not at [location].
     */
    fun viewersNear(
        wearer: Player,
        location: Location,
        radius: Double,
    ): List<Player> {
        if (!isShown(wearer)) return emptyList()
        return location.getNearbyPlayers(radius).filter { it == wearer || canSee(it, wearer) }
    }

    /**
     * Gets the players near something that [owner] put at [location]. It does not
     * show where [owner] is now, thus they see it also when [owner] is hidden.
     */
    fun viewersOfPlaced(
        owner: Player,
        location: Location,
        radius: Double,
    ): List<Player> = location.getNearbyPlayers(radius).filter { it == owner || settings.showsOthers(it.uniqueId) }

    private fun canSee(
        viewer: Player,
        wearer: Player,
    ) = settings.showsOthers(viewer.uniqueId) && viewer.canSee(wearer)
}
