package com.projectcitybuild.pcbridge.runtime.social

import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.audience.Audience
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.time.LocalDateTime
import java.util.UUID

class PlayerBlocksTest {
    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()
    private val carol = UUID.randomUUID()

    private suspend fun sessionWith(vararg players: Pair<UUID, Set<UUID>>): SessionStore {
        val session = SessionStore()
        session.mutate { state ->
            state.copy(
                players = players.associate { (uuid, blocked) ->
                    uuid to PlayerSession(
                        synced = PlayerSyncedState.Valid(blockedUuids = blocked),
                        connectedAt = LocalDateTime.now(),
                    )
                },
            )
        }
        return session
    }

    @Test
    fun `blocks apply in both directions`() = runTest {
        // Only Alice's session knows about the block (e.g. Bob's hasn't re-synced yet)
        val blocks = PlayerBlocks(sessionWith(alice to setOf(bob), bob to emptySet()))

        assertTrue(blocks.isBlockedBetween(alice, bob))
        assertTrue(blocks.isBlockedBetween(bob, alice))
    }

    @Test
    fun `unrelated players are not blocked`() = runTest {
        val blocks = PlayerBlocks(sessionWith(alice to setOf(bob), carol to emptySet()))

        assertFalse(blocks.isBlockedBetween(alice, carol))
        assertFalse(blocks.isBlockedBetween(carol, alice))
    }

    @Test
    fun `players without a session are not blocked`() = runTest {
        val blocks = PlayerBlocks(SessionStore())

        assertFalse(blocks.isBlockedBetween(alice, bob))
    }

    @Test
    fun `removes chat viewers in a block relationship with the sender, keeping the console`() = runTest {
        val blocks = PlayerBlocks(sessionWith(alice to setOf(bob), bob to emptySet(), carol to emptySet()))
        val alicePlayer = player(alice)
        val bobPlayer = player(bob)
        val carolPlayer = player(carol)
        val console = mock<ConsoleCommandSender>()
        val viewers = mutableSetOf<Audience>(alicePlayer, bobPlayer, carolPlayer, console)

        blocks.removeBlockedViewers(sender = bob, viewers = viewers)

        assertEquals(setOf<Audience>(bobPlayer, carolPlayer, console), viewers)
    }

    private fun player(uuid: UUID): Player = mock { on { uniqueId } doReturn uuid }

    @Test
    fun `applying a block locally updates both online players`() = runTest {
        val session = sessionWith(alice to emptySet(), bob to emptySet())
        val blocks = PlayerBlocks(session)
        val bobAlt = UUID.randomUUID()

        blocks.applyBlockLocally(blocker = alice, blockedUuids = listOf(bob, bobAlt))

        assertTrue(session.state.players[alice]!!.syncedValue!!.blockedUuids.containsAll(listOf(bob, bobAlt)))
        assertTrue(session.state.players[bob]!!.syncedValue!!.blockedUuids.contains(alice))
        assertTrue(blocks.isBlockedBetween(bobAlt, alice))
    }
}
