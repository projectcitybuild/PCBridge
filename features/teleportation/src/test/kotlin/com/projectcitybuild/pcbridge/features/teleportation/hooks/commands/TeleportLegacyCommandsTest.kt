package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.FakeMinecraftDispatcher
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportFlags
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.UUID

class TeleportLegacyCommandsTest {
    private val player = mock<Player>().also {
        whenever(it.name).thenReturn("Notch")
    }
    private val target = mock<Player>().also {
        whenever(it.name).thenReturn("Alex")
    }

    private val server = mock<Server>().also {
        whenever(it.onlinePlayers).thenReturn(listOf(player, target))
    }

    private val source = mock<CommandSourceStack>()

    private val operator = mock<Player>().also {
        whenever(it.name).thenReturn("Operator")
        whenever(it.hasPermission(any<String>())).thenReturn(true)
    }

    private val plugin = mock<Plugin>()

    private val application = mock<TeleportService>()
    private val random = TeleportRandomCommand(plugin, application)

    private val commands = TeleportLegacyCommands(
        plugin = plugin,
        server = server,
        teleportService = application,
    ).commands()

    private val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
        whenever(source.sender).thenReturn(operator)
        root.addChild(
            TeleportCommand(
                plugin = plugin,
                server = server,
                application = application,
                to = TeleportToCommand(plugin, server, application),
                here = TeleportHereCommand(plugin, server, application),
                send = TeleportSendCommand(plugin, server, application),
                all = TeleportAllCommand(plugin, server, application),
                position = TeleportPosCommand(plugin, application),
                random = random,
                back = TeleportBackCommand(plugin, server, application),
                history = TeleportHistoryCommand(plugin, mock(), mock(), TeleportHistoryGoCommand(plugin, mock())),
                accept = TeleportAcceptCommand(plugin, server, application),
                deny = TeleportDenyCommand(plugin, server, application),
                cancel = TeleportCancelCommand(plugin, server, application),
                mode = TeleportModeCommand(plugin, mock()),
            ).literal(),
        )
        commands.forEach { root.addChild(it.literal()) }
    }

    @BeforeEach
    fun setUp() {
        FakeMinecraftDispatcher.install(Dispatchers.Unconfined)
    }

    @Test
    fun `only back and rtp remain registered when teleportation commands are disabled`() {
        val registered = TeleportLegacyCommands(
            plugin = plugin,
            server = server,
            teleportService = application,
        ).commands(includeTeleportationCommands = false)

        assertEquals(listOf("back", "return", "rtp"), registered.map { it.literal().name })
    }

    @Test
    fun `legacy commands need the Essentials permission and each PCBridge permission`() {
        val request = TeleportationPermissions.REQUEST.node
        val others = TeleportationPermissions.OTHERS.node
        val force = TeleportationPermissions.FORCE.node

        mapOf(
            "tpa" to listOf("essentials.tpa", request),
            "tpahere" to listOf("essentials.tpahere", request),
            "tpo" to listOf("essentials.tpo", request, force),
            "tphere" to listOf("essentials.tphere", others, force),
            "tpohere" to listOf("essentials.tpohere", others, force),
        ).forEach { (name, permissions) ->
            val command = commands.single { it.literal().name == name }.literal()

            grantOnly(permissions)
            assertTrue(command.canUse(source), "/$name must be available with $permissions")
            permissions.forEach { missing ->
                grantOnly(permissions - missing)
                assertFalse(command.canUse(source), "/$name must not be available without $missing")
            }
        }
    }

    @Test
    fun `tp shorthand and random teleport use the PCBridge permissions`() {
        val tpPlayer = dispatcher.root.getChild("tp").getChild("player")
        val randomAlias = commands.single { it.literal().name == "rtp" }.literal()
        val randomSubcommand = dispatcher.root.getChild("tp").getChild("random")

        grantOnly(listOf("essentials.tp"))
        assertFalse(tpPlayer.canUse(source), "The command would be refused without the request permission")
        assertFalse(randomAlias.canUse(source))
        assertFalse(randomSubcommand.canUse(source))

        grantOnly(listOf(TeleportationPermissions.REQUEST.node, TeleportationPermissions.RANDOM.node))
        assertTrue(tpPlayer.canUse(source))
        assertTrue(randomAlias.canUse(source))
        assertTrue(randomSubcommand.canUse(source))
    }

    @Test
    fun `tp shorthand and to execute the normal teleport operation`() {
        executeCommand("tp Notch")
        executeCommand("tp to Notch")

        runBlocking {
            verify(application, times(2)).to(operator, player, TeleportFlags())
        }
    }

    @Test
    fun `tp cancel ends all requests or only the request to one player`() {
        val playerId = UUID.randomUUID()
        whenever(player.uniqueId).thenReturn(playerId)

        executeCommand("tp cancel")
        executeCommand("tp cancel Notch")

        verify(application).cancel(operator)
        verify(application).cancel(operator, playerId)
    }

    @Test
    fun `here and send execute with default flags`() {
        executeCommand("tp here Notch")
        executeCommand("tp send Notch Alex")

        runBlocking {
            verify(application).here(operator, player, TeleportFlags())
            verify(application).send(operator, player, target, TeleportFlags())
        }
    }

    @Test
    fun `force and silent options are passed to each teleport operation`() {
        val flags = TeleportFlags(force = true, silent = true)

        executeCommand("tp to Notch --force --silent")
        executeCommand("tp here Notch --force --silent")
        executeCommand("tp send Notch Alex --force --silent")

        runBlocking {
            verify(application).to(operator, player, flags)
            verify(application).here(operator, player, flags)
            verify(application).send(operator, player, target, flags)
        }
    }

    @Test
    fun `legacy here aliases execute normal and forced operations`() {
        val forced = TeleportFlags(force = true)

        runBlocking {
            executeCommand("tphere Notch")
            executeCommand("tpohere Notch")
            verify(application, times(2)).here(operator, player, forced)

            executeCommand("tpall")
            verify(application).all(operator, null, forced)

            executeCommand("tpall Notch")
            verify(application).all(operator, player, forced)
        }
    }

    @Test
    fun `legacy forced operations are denied without force permission`() {
        whenever(operator.hasPermission(TeleportationPermissions.FORCE.node)).thenReturn(false)
        whenever(operator.hasPermission("essentials.tpohere")).thenReturn(false)

        listOf("tpohere Notch", "tpall", "tpall Notch").forEach { input ->
            assertThrows(CommandSyntaxException::class.java) {
                executeCommand(input)
            }
        }

        verifyNoInteractions(application)
    }

    @Test
    fun `legacy command argument forms match their canonical operations`() {
        listOf(
            "tpahere Notch",
            "tpaccept",
            "tpaccept Notch",
            "tpyes",
            "tpno",
            "tpdeny",
            "tpdeny Notch",
            "tpcancel",
            "tpacancel Notch",
            "tpo Notch",
            "tpohere Notch",
            "tphere Notch",
            "tpall",
            "tpall Notch",
            "tppos 1 64 -2",
            "tppos 1 64 -2 90",
            "tppos 1 64 -2 90 45",
            "back",
            "back Notch",
            "return",
            "return Notch",
            "rtp",
        ).forEach { input ->
            val parse = dispatcher.parse(input, source)
            assertTrue(parse.exceptions.isEmpty(), "Could not parse: $input")
            assertFalse(parse.reader.canRead(), "Unparsed input remains: $input")
        }
    }

    @Test
    fun `legacy tpall does not accept force or silent flags`() {
        listOf(
            "tpall --force",
            "tpall --silent",
            "tpall -f",
            "tpall -s",
            "tpall Notch --force",
            "tpall Notch --silent",
            "tpall Notch -f",
            "tpall Notch -s",
        ).forEach { input ->
            val parse = dispatcher.parse(input, source)
            assertTrue(
                parse.exceptions.isNotEmpty() || parse.reader.canRead(),
                "Unexpectedly accepted legacy option: $input",
            )
        }
    }

    @Test
    fun `legacy tppos does not accept a world argument`() {
        val parse = dispatcher.parse("tppos 1 64 -2 world", source)
        assertTrue(
            parse.exceptions.isNotEmpty() || parse.reader.canRead(),
            "Unexpectedly accepted a world argument",
        )
    }

    @Test
    fun `an unexpected failure is reported to the sender`() = runBlocking {
        whenever(application.all(any(), anyOrNull(), any())).thenThrow(RuntimeException("failure"))
        whenever(application.position(any(), any(), any(), any(), anyOrNull(), anyOrNull()))
            .thenThrow(RuntimeException("failure"))

        listOf("tpall", "tpall Notch", "tppos 1 64 -2").forEach(::executeCommand)

        verify(operator, times(3)).sendMessage(l10n.errors.commandUnexpectedError)
    }

    private fun grantOnly(permissions: List<String>) {
        whenever(operator.hasPermission(any<String>())).thenAnswer { it.getArgument<String>(0) in permissions }
    }

    private fun executeCommand(input: String) {
        dispatcher.execute(dispatcher.parse(input, source))
    }
}
