package com.projectcitybuild.pcbridge.runtime.state.data

import java.util.UUID

/**
 * @param players The session of each player, by the UUID of the player.
 * @param superseded The session of a connection that a newer connection of the
 * same player replaced in [players], while the older connection was still
 * online. The older connection uses it until it quits. This occurs when a
 * player connects again before the server processed the quit of the previous
 * connection.
 */
data class Session(
    val players: Map<UUID, PlayerSession> = mapOf(),
    val superseded: Map<UUID, PlayerSession> = mapOf(),
) {
    /**
     * Gets the session that belongs to the connection of the player entity
     * [entityId]. A session that no entity joined with yet belongs to any
     * entity of the player.
     */
    fun sessionOf(
        uuid: UUID,
        entityId: Int,
    ): PlayerSession? {
        superseded[uuid]?.takeIf { it.entityId == entityId }?.let { return it }
        return players[uuid]?.takeIf { it.entityId == null || it.entityId == entityId }
    }

    /**
     * Sets [playerSession] as the session of a new connection of the player.
     *
     * If a player joined with the current session, that connection did not
     * quit yet. Its session moves to [superseded], thus the connection can end
     * its own session when it quits.
     */
    fun withNewConnection(
        uuid: UUID,
        playerSession: PlayerSession,
    ): Session {
        val previous = players[uuid]
        return copy(
            players = players + (uuid to playerSession),
            superseded = if (previous?.entityId != null) superseded + (uuid to previous) else superseded,
        )
    }
}
