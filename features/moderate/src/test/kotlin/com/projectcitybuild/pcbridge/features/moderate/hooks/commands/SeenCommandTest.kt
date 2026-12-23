package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.datetime.services.DateTimeFormatter
import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

class SeenCommandTest {
    private val uuid = UUID.randomUUID()
    private val sender = mock<CommandSender>().also {
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }
    private val server = mock<Server>().also {
        whenever(it.onlinePlayers).thenReturn(emptyList())
    }
    private val playerLookup = mock<PlayerLookup>()
    private val playerHttpService = mock<PlayerHttpService>()
    private val dateTimeFormatter = DateTimeFormatter(Locale.US, ZoneOffset.UTC)

    @Test
    fun `shows when an offline player was last seen`() = runTest {
        val lastSeenAt = "2026-12-20T10:00:00.000000Z"
        whenever(playerLookup.findUuid("Steve")).thenReturn(uuid)
        val data = mock<MinecraftPlayerData>()
        whenever(data.lastSeenAt).thenReturn(lastSeenAt)
        whenever(playerHttpService.get(uuid)).thenReturn(data)

        runCommand("seen Steve")

        verify(sender).sendMessage(
            l10n.moderation.playerLastSeen(
                name = "Steve",
                date = dateTimeFormatter.convert(Instant.parse(lastSeenAt).epochSecond),
                age = "4d",
            ),
        )
    }

    @Test
    fun `does not ask the API about an online player`() = runTest {
        val player = mock<Player>()
        whenever(player.name).thenReturn("Steve")
        whenever(server.onlinePlayers).thenReturn(listOf(player))

        runCommand("seen Steve")

        verify(sender).sendMessage(l10n.moderation.playerIsOnline("Steve"))
        verifyNoInteractions(playerHttpService)
    }

    @Test
    fun `says that a player who the API does not know was never seen`() = runTest {
        whenever(playerLookup.findUuid("Steve")).thenReturn(uuid)
        whenever(playerHttpService.get(uuid)).thenAnswer { throw ResponseParserError.NotFound(null) }

        runCommand("seen Steve")

        verify(sender).sendMessage(l10n.moderation.playerNeverSeen("Steve"))
    }

    @Test
    fun `says that no account has an unknown name`() = runTest {
        val badRequest = HttpException(Response.error<Unit>(400, okhttp3.ResponseBody.create(null, "")))
        whenever(playerLookup.findUuid("Nobody")).thenAnswer { throw badRequest }

        runCommand("seen Nobody")

        verify(sender).sendMessage(l10n.moderation.errorPlayerUnknown("Nobody"))
        verifyNoInteractions(playerHttpService)
    }

    @Test
    fun `cannot be used without permission`() = runTest {
        whenever(sender.hasPermission("pcbridge.moderate.seen")).thenReturn(false)

        assertThrows<CommandSyntaxException> {
            runCommand("seen Steve")
        }

        verifyNoInteractions(playerLookup, playerHttpService)
    }

    private suspend fun runCommand(input: String) = coroutineScope {
        val command = SeenCommand(
            plugin = mock<Plugin>(),
            server = server,
            playerLookup = playerLookup,
            playerHttpService = playerHttpService,
            dateTimeFormatter = dateTimeFormatter,
            time = LocalizedTime(Clock.fixed(Instant.parse("2026-12-24T11:00:00Z"), ZoneOffset.UTC)),
            taskExecutor = CoroutineScopeCommandTaskExecutor(this),
        )
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())

        val source = mock<CommandSourceStack>()
        whenever(source.sender).thenReturn(sender)
        dispatcher.execute(input, source)
    }
}
