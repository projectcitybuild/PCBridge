package com.projectcitybuild.pcbridge.runtime.social

import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import net.kyori.adventure.audience.Audience
import org.bukkit.entity.Player
import java.util.UUID

/**
 * Answers whether two online players have blocked each other.
 *
 * Blocks always apply in both directions: if either player blocked the
 * other, neither sees the other's chat, join/leave messages, teleport
 * requests or private messages.
 */
class PlayerBlocks(
    private val session: SessionStore,
) {
    fun isBlockedBetween(
        first: UUID,
        second: UUID,
    ): Boolean {
        if (first == second) return false

        val players = session.state.players
        // The API returns block relationships in both directions, but a block made
        // on this server is applied locally before the API re-syncs both players,
        // so check both sides
        return players[first]?.syncedValue?.blockedUuids?.contains(second) == true ||
            players[second]?.syncedValue?.blockedUuids?.contains(first) == true
    }

    /**
     * Removes players in a block relationship with the sender from a message's
     * audience. Non-player viewers (e.g. the console) are kept.
     */
    fun removeBlockedViewers(
        sender: UUID,
        viewers: MutableSet<Audience>,
    ) {
        viewers.removeIf { viewer ->
            viewer is Player && isBlockedBetween(sender, viewer.uniqueId)
        }
    }

    /**
     * Immediately hides the two players from each other on this server, without
     * waiting for the API to re-sync them.
     */
    suspend fun applyBlockLocally(
        blocker: UUID,
        blockedUuids: Collection<UUID>,
    ) {
        session.mutate { state ->
            val players = state.players.toMutableMap()

            players[blocker]?.let { session ->
                val synced = session.syncedValue ?: return@let
                players[blocker] = session.copy(synced = synced.copy(blockedUuids = synced.blockedUuids + blockedUuids))
            }
            blockedUuids.forEach { blocked ->
                val session = players[blocked] ?: return@forEach
                val synced = session.syncedValue ?: return@forEach
                players[blocked] = session.copy(synced = synced.copy(blockedUuids = synced.blockedUuids + blocker))
            }
            state.copy(players = players)
        }
    }
}
