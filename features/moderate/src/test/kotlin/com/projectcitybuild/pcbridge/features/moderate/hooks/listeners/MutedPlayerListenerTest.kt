package com.projectcitybuild.pcbridge.features.moderate.hooks.listeners

import com.projectcitybuild.pcbridge.runtime.state.data.PlayerProfile
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import io.papermc.paper.event.player.AsyncChatEvent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID
import java.util.logging.Logger

class MutedPlayerListenerTest {
    private val uuid = UUID.randomUUID()
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(uuid)
        whenever(it.name).thenReturn("Steve")
    }
    private val session = SessionStore()
    private val logger = mock<Logger>()
    private val listener = MutedPlayerListener(session, logger)

    @Test
    fun `stops and logs the chat of a muted player`() = runTest {
        join(muted = true)
        val event = chat("hello")

        listener.onChat(event)

        verify(event).isCancelled = true
        verify(logger).info("[Muted] Steve ($uuid): hello")
    }

    @Test
    fun `stops and logs the message commands of a muted player`() = runTest {
        join(muted = true)

        listOf("/msg Alex hi", "/minecraft:me waves", "/mail send Alex hi").forEach { input ->
            val event = command(input)

            listener.onCommand(event)

            verify(event).isCancelled = true
            verify(logger).info("[Muted] Steve ($uuid): $input")
        }
    }

    @Test
    fun `a muted player can use other commands`() = runTest {
        join(muted = true)
        val event = command("/mail read 1")

        listener.onCommand(event)

        verify(event, never()).isCancelled = any()
        verifyNoInteractions(logger)
    }

    @Test
    fun `does not stop or log the chat of other players`() = runTest {
        join(muted = false)
        val event = chat("hello")

        listener.onChat(event)

        verify(event, never()).isCancelled = any()
        verifyNoInteractions(logger)
    }

    private suspend fun join(muted: Boolean) = session.mutate { state ->
        val synced = PlayerSyncedState.Valid(player = PlayerProfile(id = 1, muted = muted))
        state.copy(players = mapOf(uuid to PlayerSession(synced, LocalDateTime.now())))
    }

    private fun chat(message: String) = mock<AsyncChatEvent>().also {
        whenever(it.player).thenReturn(player)
        whenever(it.message()).thenReturn(Component.text(message))
    }

    private fun command(input: String) = mock<PlayerCommandPreprocessEvent>().also {
        whenever(it.player).thenReturn(player)
        whenever(it.message).thenReturn(input)
    }
}
