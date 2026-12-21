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
                val prev = state
                mutex.withLock { _state = mutation(_state) }
                log.debug(
                    "Session state mutated",
                    mapOf(
                        "prev" to prev,
                        "next" to state,
                    ),
                )
            }
        }
}
