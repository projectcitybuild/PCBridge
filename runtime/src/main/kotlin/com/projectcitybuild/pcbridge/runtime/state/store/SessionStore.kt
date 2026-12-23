package com.projectcitybuild.pcbridge.runtime.state.store

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory
import com.projectcitybuild.pcbridge.runtime.state.data.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

private val mutex = Mutex()

class SessionStore {
    private val tracer = TracerFactory.make("session")

    val state: Session
        get() = _state

    @Volatile
    private var _state = Session()

    /**
     * Records that the player entity [entityId] joined with the current session
     * of the player. A session that has an entity already does not change.
     */
    suspend fun bindEntity(
        uuid: UUID,
        entityId: Int,
    ) = mutate { state ->
        val current = state.players[uuid]
        if (current == null || current.entityId != null) {
            state
        } else {
            state.copy(players = state.players + (uuid to current.copy(entityId = entityId)))
        }
    }

    suspend fun mutate(mutation: (Session) -> Session) =
        withContext(Dispatchers.IO) {
            tracer.trace("mutate") {
                val (prev, next) = mutex.withLock {
                    val prev = _state
                    val next = mutation(prev)
                    _state = next
                    prev to next
                }
                describeSessionChange(prev, next)?.let { change ->
                    log.debug("Session state mutated", change)
                }
            }
        }
}

/**
 * Describes a change for the log. The sessions contain personal data, thus the
 * description has only the UUIDs of the players whose sessions changed.
 *
 * @return the description, or null if no session changed.
 */
internal fun describeSessionChange(
    prev: Session,
    next: Session,
): Map<String, Any>? {
    val added = next.players.keys - prev.players.keys
    val removed = prev.players.keys - next.players.keys
    val updated = next.players.keys.filter { it in prev.players && prev.players[it] != next.players[it] }
    val superseded = (prev.superseded.keys + next.superseded.keys)
        .filter { prev.superseded[it] != next.superseded[it] }
    val changes = mapOf(
        "added" to added,
        "removed" to removed,
        "updated" to updated,
        "superseded" to superseded,
    ).filterValues { it.isNotEmpty() }

    if (changes.isEmpty()) return null
    return changes.mapValues { (_, uuids) -> uuids.joinToString() } + ("player_count" to next.players.size)
}
