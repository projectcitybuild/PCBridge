package com.projectcitybuild.pcbridge.features.social.hooks.listeners

import com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID

class BlockedConnectionMessageListenerTest {
    private val joiner = player("Joiner")
    private val blocked = player("Blocked")
    private val bystander = player("Bystander")
    private val console = mock<ConsoleCommandSender>()
    private val server = mock<Server>()
    private val message = Component.text("Joiner joined")

    init {
        whenever(server.onlinePlayers).thenReturn(setOf(joiner, blocked, bystander))
        whenever(server.consoleSender).thenReturn(console)
    }

    private fun player(name: String): Player {
        val uuid = UUID.randomUUID()
        return mock {
            on { uniqueId } doReturn uuid
            on { this.name } doReturn name
        }
    }

    private suspend fun listener(vararg blocks: Pair<Player, Player>): BlockedConnectionMessageListener {
        val session = SessionStore()
        session.mutate { state ->
            state.copy(
                players = listOf(joiner, blocked, bystander).associate { player ->
                    val blockedUuids = blocks.filter { it.first == player }.map { it.second.uniqueId }.toSet()
                    player.uniqueId to PlayerSession(PlayerSyncedState.Valid(blockedUuids = blockedUuids), LocalDateTime.now())
                },
            )
        }
        return BlockedConnectionMessageListener(server, PlayerBlocks(session))
    }

    @Test
    fun `sends the join message to everyone except blocked players`() = runTest {
        val listener = listener(blocked to joiner)
        val event = mock<PlayerJoinEvent> {
            on { player } doReturn joiner
            on { joinMessage() } doReturn message
        }

        listener.onPlayerJoin(event)

        verify(event).joinMessage(null)
        verify(bystander).sendMessage(message)
        verify(joiner).sendMessage(message)
        verify(console).sendMessage(message)
        verify(blocked, never()).sendMessage(any<Component>())
    }

    @Test
    fun `leaves the join message alone when nobody has blocked the joiner`() = runTest {
        val listener = listener()
        val event = mock<PlayerJoinEvent> {
            on { player } doReturn joiner
            on { joinMessage() } doReturn message
        }

        listener.onPlayerJoin(event)

        verify(event, never()).joinMessage(anyOrNull())
        verify(bystander, never()).sendMessage(any<Component>())
    }

    @Test
    fun `hides the leave message from players the leaver blocked`() = runTest {
        val listener = listener(joiner to blocked)
        val event = mock<PlayerQuitEvent> {
            on { player } doReturn joiner
            on { quitMessage() } doReturn message
        }

        listener.onPlayerQuit(event)

        verify(event).quitMessage(null)
        verify(bystander).sendMessage(message)
        verify(blocked, never()).sendMessage(any<Component>())
    }
}
