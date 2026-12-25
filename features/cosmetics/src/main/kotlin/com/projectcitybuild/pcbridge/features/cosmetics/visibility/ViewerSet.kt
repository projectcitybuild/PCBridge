package com.projectcitybuild.pcbridge.features.cosmetics.visibility

import org.bukkit.entity.Player

/**
 * Remembers which players see something, and finds the difference to a new list.
 *
 * It uses the entity ID, because a player who connects again has a new client
 * that did not receive anything.
 */
class ViewerSet {
    private var viewers: Map<Int, Player> = emptyMap()

    val all: List<Player> get() = viewers.values.filter { it.isOnline }

    class Change(
        val added: List<Player>,
        /** The players who are online, but must not see it now. */
        val removed: List<Player>,
    )

    fun update(players: Collection<Player>): Change {
        val previous = viewers
        val next = players.associateBy { it.entityId }
        viewers = next
        return Change(
            added = next.filterKeys { it !in previous }.values.toList(),
            removed = previous.filterKeys { it !in next }.values.filter { it.isOnline },
        )
    }

    fun clear(): List<Player> = update(emptyList()).removed
}
