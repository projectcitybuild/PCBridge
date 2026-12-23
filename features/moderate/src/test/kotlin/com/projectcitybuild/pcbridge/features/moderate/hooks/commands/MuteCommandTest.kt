package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerProfile
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID

class MuteCommandTest {
    private val uuid = UUID.randomUUID()
    private val sender = mock<CommandSender>().also {
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }
    private val server = mock<Server>()
    private val playerLookup = mock<PlayerLookup>()
    private val playerHttpService = mock<PlayerHttpService>()
    private val session = SessionStore()

    @Test
    fun `mute and unmute change the player in the API and in the session`() = runTest {
        whenever(playerLookup.findUuid("Steve")).thenReturn(uuid)
        session.mutate { state ->
            val synced = PlayerSyncedState.Valid(player = PlayerProfile(id = 1))
            state.copy(players = mapOf(uuid to PlayerSession(synced, LocalDateTime.now())))
        }

        runCommand(muted = true, "mute Steve")

        verify(playerHttpService).setMuted(uuid, true)
        assertEquals(true, isMuted())

        runCommand(muted = false, "unmute Steve")

        verify(playerHttpService).setMuted(uuid, false)
        assertEquals(false, isMuted())
    }

    @Test
    fun `cannot be used without permission`() = runTest {
        whenever(sender.hasPermission(any<String>())).thenReturn(false)

        assertThrows<CommandSyntaxException> { runCommand(muted = true, "mute Steve") }

        verifyNoInteractions(playerHttpService)
    }

    private fun isMuted() = session.state.players[uuid]?.syncedValue?.player?.muted

    private suspend fun runCommand(
        muted: Boolean,
        input: String,
    ) = coroutineScope {
        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(sender)
        val command = MuteCommand(
            muted = muted,
            plugin = mock<Plugin>(),
            server = server,
            playerLookup = playerLookup,
            playerHttpService = playerHttpService,
            session = session,
            taskExecutor = CoroutineScopeCommandTaskExecutor(this),
        )
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())
        dispatcher.execute(input, source)
    }
}
