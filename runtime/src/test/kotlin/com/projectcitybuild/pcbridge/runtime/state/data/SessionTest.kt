package com.projectcitybuild.pcbridge.runtime.state.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.UUID

class SessionTest {
    private val uuid = UUID.randomUUID()

    private fun playerSession(
        connectedAt: String,
        entityId: Int?,
    ) = PlayerSession(
        synced = PlayerSyncedState.Unavailable,
        connectedAt = LocalDateTime.parse(connectedAt),
        entityId = entityId,
    )

    @Test
    fun `a new connection supersedes the session of a connection that joined`() {
        val old = playerSession("2026-11-28T00:00:00", entityId = 1)
        val new = playerSession("2026-11-28T00:10:00", entityId = null)

        val state = Session(players = mapOf(uuid to old)).withNewConnection(uuid, new)

        assertSame(new, state.players[uuid])
        assertSame(old, state.superseded[uuid])
    }

    @Test
    fun `a new connection replaces a session that no player joined with`() {
        val aborted = playerSession("2026-11-28T00:00:00", entityId = null)
        val new = playerSession("2026-11-28T00:10:00", entityId = null)

        val state = Session(players = mapOf(uuid to aborted)).withNewConnection(uuid, new)

        assertSame(new, state.players[uuid])
        assertEquals(emptyMap<UUID, PlayerSession>(), state.superseded)
    }

    @Test
    fun `each connection finds its own session`() {
        val old = playerSession("2026-11-28T00:00:00", entityId = 1)
        val new = playerSession("2026-11-28T00:10:00", entityId = null)
        val state = Session(players = mapOf(uuid to old)).withNewConnection(uuid, new)

        assertSame(old, state.sessionOf(uuid, entityId = 1))
        assertSame(new, state.sessionOf(uuid, entityId = 2))

        val joined = state.copy(players = mapOf(uuid to new.copy(entityId = 2)), superseded = emptyMap())
        assertNull(joined.sessionOf(uuid, entityId = 1))
    }
}
