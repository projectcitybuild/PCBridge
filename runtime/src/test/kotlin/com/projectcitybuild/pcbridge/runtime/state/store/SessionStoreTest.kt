package com.projectcitybuild.pcbridge.runtime.state.store

import com.projectcitybuild.pcbridge.core.testsupport.apiPlayer
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.Session
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.UUID

class SessionStoreTest {
    private val nickname = "Secret Nickname"
    private val playerSession = PlayerSession.fromPlayerData(
        data = apiPlayerData(player = apiPlayer().copy(nickname = nickname)),
        connectedAt = LocalDateTime.parse("2026-01-01T00:00:00"),
    )

    @Test
    fun `change description has only the players whose sessions changed`() {
        val unchanged = UUID.randomUUID()
        val added = UUID.randomUUID()
        val removed = UUID.randomUUID()
        val updated = UUID.randomUUID()
        val superseded = UUID.randomUUID()

        val change = describeSessionChange(
            prev = Session(players = listOf(unchanged, removed, updated).associateWith { playerSession }),
            next = Session(
                players = mapOf(
                    unchanged to playerSession,
                    added to playerSession,
                    updated to playerSession.copy(entityId = 1),
                ),
                superseded = mapOf(superseded to playerSession),
            ),
        )

        assertEquals(
            mapOf(
                "added" to "$added",
                "removed" to "$removed",
                "updated" to "$updated",
                "superseded" to "$superseded",
                "player_count" to 3,
            ),
            change,
        )
    }

    @Test
    fun `no description when no session changed`() {
        val state = Session(players = mapOf(UUID.randomUUID() to playerSession))

        assertNull(describeSessionChange(state, state.copy()))
    }

    @Test
    fun `text of a session does not contain the nickname of a player`() {
        val state = Session(players = mapOf(UUID.randomUUID() to playerSession))

        assertFalse(nickname in state.toString(), state.toString())
    }
}
