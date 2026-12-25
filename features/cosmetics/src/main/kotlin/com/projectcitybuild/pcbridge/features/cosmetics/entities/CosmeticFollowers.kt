package com.projectcitybuild.pcbridge.features.cosmetics.entities

import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import org.bukkit.Location
import org.bukkit.entity.Entity

/**
 * Keeps one entity for each player who wears a cosmetic, and moves it with the
 * player.
 *
 * @param configure Sets up a new entity for the style.
 */
class CosmeticFollowers<S : Any, E : Entity>(
    private val entities: CosmeticEntities,
    private val type: Class<E>? = null,
    private val typeOf: (S) -> Class<out E> = { checkNotNull(type) { "The type of the entity is necessary" } },
    private val configure: (S, E) -> Unit,
) {
    private class Follower<S : Any, E : Entity>(
        val style: S,
        val cosmetic: CosmeticEntity<out E>,
    )

    /** The key is the entity ID of the player. */
    private val followers = mutableMapOf<Int, Follower<S, E>>()

    /**
     * @param styleOf Null if the player must not have an entity now.
     * @param positionOf Gets the new location. The second argument is the entity,
     * or null if there is none yet.
     */
    fun update(
        frame: CosmeticFrame,
        styleOf: (FramePlayer) -> S?,
        positionOf: (FramePlayer, E?) -> Location,
    ) {
        frame.players.forEach { wearer -> update(frame, wearer, styleOf, positionOf) }

        val online = frame.players.map { it.player.entityId }.toSet()
        followers.keys.filter { it !in online }.forEach(::remove)
    }

    private fun update(
        frame: CosmeticFrame,
        wearer: FramePlayer,
        styleOf: (FramePlayer) -> S?,
        positionOf: (FramePlayer, E?) -> Location,
    ) {
        val key = wearer.player.entityId
        val style = styleOf(wearer)?.takeIf { wearer.viewers.isNotEmpty() }
        val current = followers[key]
        val canContinue = current != null &&
            current.style === style &&
            current.cosmetic.isValid &&
            current.cosmetic.entity.world == wearer.location.world
        if (current != null && !canContinue) remove(key)
        if (style == null) return

        if (canContinue) {
            val entity = checkNotNull(current).cosmetic.entity
            val position = positionOf(wearer, entity)
            if (entity.location != position) entity.teleport(position)
            if (frame.isEvery(VISIBILITY_FRAMES)) current.cosmetic.showTo(wearer.viewers)
        } else if (frame.isEvery(VISIBILITY_FRAMES)) {
            // Not in each frame, because a different plugin can refuse the entity.
            entities.spawn(positionOf(wearer, null), typeOf(style)) { configure(style, it) }?.let { cosmetic ->
                followers[key] = Follower(style, cosmetic)
                cosmetic.showTo(wearer.viewers)
            }
        }
    }

    private fun remove(key: Int) {
        followers.remove(key)?.cosmetic?.remove()
    }

    private companion object {
        const val VISIBILITY_FRAMES = 5
    }
}
