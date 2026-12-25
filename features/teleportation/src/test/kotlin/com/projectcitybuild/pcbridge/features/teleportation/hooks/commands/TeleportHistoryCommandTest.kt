package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftTeleportLocationData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.TeleportHttpService
import com.projectcitybuild.pcbridge.features.teleportation.FakeMinecraftDispatcher
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportHistoryService
import com.projectcitybuild.pcbridge.platform.paper.teleportation.PlayerTeleporter
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class TeleportHistoryCommandTest {
    private val teleportId = UUID.fromString("0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d")
    private val survivalId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000")
    private val creativeId = UUID.fromString("7b1f3c9e-2a4d-4e8f-9c0b-1d2e3f4a5b6c")
    private val playerId = UUID.randomUUID()

    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
        whenever(it.hasPermission(TeleportationPermissions.HISTORY.node)).thenReturn(true)
    }
    private val source = mock<CommandSourceStack>().also {
        whenever(it.sender).thenReturn(player)
    }
    private val server = mock<Server>()
    private val api = mock<TeleportHttpService>()
    private val teleporter = mock<PlayerTeleporter>()
    private val plugin = mock<Plugin>()
    private val remoteConfig = mock<RemoteConfig>().also {
        whenever(it.latest).thenReturn(RemoteConfigVersion(1, RemoteConfigKeyValues()))
    }

    private val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
        val history = TeleportHistoryService(server, api, teleporter)
        root.addChild(
            TeleportHistoryCommand(
                plugin = plugin,
                history = history,
                remoteConfig = remoteConfig,
                go = TeleportHistoryGoCommand(plugin, history),
                clock = Clock.fixed(Instant.parse("2026-12-02T16:35:00Z"), ZoneOffset.UTC),
            ).literal(),
        )
    }

    private val teleport = MinecraftPlayerTeleportData(
        id = teleportId.toString(),
        from = MinecraftTeleportLocationData(survivalId.toString(), "survival", 10.5, 64.0, -20.25, 30.0, -90.0),
        to = MinecraftTeleportLocationData(creativeId.toString(), "creative", 300.0, 70.0, 12.0, 0.0, 180.0),
        teleportedAt = "2026-12-02T16:30:00.000000Z",
    )

    @BeforeEach
    fun setUp() {
        FakeMinecraftDispatcher.install(Dispatchers.Unconfined)
    }

    @Test
    fun `history and its locations need the permission`() {
        whenever(player.hasPermission(TeleportationPermissions.HISTORY.node)).thenReturn(false)

        listOf("history", "history 2", "history go $teleportId from").forEach { input ->
            assertThrows(CommandSyntaxException::class.java, { execute(input) }, input)
        }
        verifyNoInteractions(api)
    }

    @Test
    fun `each location in the list has a link to itself`() = runBlocking {
        whenever(api.all(eq(playerId), eq(2), any()))
            .thenReturn(PaginatedList(listOf(teleport), currentPage = 2, perPage = 1, to = 2, total = 2))

        execute("history 2")

        val message = argumentCaptor<Component>()
        verify(player).sendMessage(message.capture())
        val text = PlainTextComponentSerializer.plainText().serialize(message.firstValue)
        assertTrue(text.contains("5m ago: survival (10, 64, -21) → creative (300, 70, 12)"), text)
        assertEquals(
            listOf(
                ClickEvent.runCommand("/tp history go $teleportId from"),
                ClickEvent.runCommand("/tp history go $teleportId to"),
                ClickEvent.runCommand("/tp history 1"),
            ),
            message.firstValue.clickEvents(),
        )
    }

    @Test
    fun `an empty history is not the same as a page that does not exist`() = runBlocking {
        whenever(api.all(eq(playerId), any(), any()))
            .thenReturn(PaginatedList(emptyList(), currentPage = 1, perPage = 15, to = null, total = 0))

        execute("history")
        verify(player).sendMessage(l10n.teleportation.teleportHistoryEmpty)

        execute("history 9")
        verify(player).sendMessage(l10n.pagination.errorPageNotFound)
    }

    @Test
    fun `go moves the player to the selected end of the teleport`() = runBlocking {
        val survival = world(survivalId, "survival")
        val creative = world(creativeId, "creative")
        whenever(api.get(playerId, teleportId)).thenReturn(teleport)
        whenever(player.location).thenReturn(Location(survival, 10.5, 64.0, -20.25))

        execute("history go $teleportId from")
        verify(teleporter).move(eq(player), eq(Location(survival, 10.5, 64.0, -20.25, -90f, 30f)), any(), any())

        execute("history go $teleportId to")
        verify(teleporter).move(eq(player), eq(Location(creative, 300.0, 70.0, 12.0, 180f, 0f)), any(), any())
    }

    @Test
    fun `go does not move the player if the teleport is not in their history`() = runBlocking {
        whenever(api.get(playerId, teleportId)).thenReturn(null)

        execute("history go $teleportId from")

        verify(player).sendMessage(l10n.teleportation.errorTeleportHistoryEntryMissing)
        verifyNoInteractions(teleporter)
    }

    @Test
    fun `go does not use a different world with the same name`() = runBlocking {
        val replacement = world(UUID.randomUUID(), "survival")
        whenever(server.getWorld("survival")).thenReturn(replacement)
        whenever(api.get(playerId, teleportId)).thenReturn(teleport)

        execute("history go $teleportId from")

        verify(player).sendMessage(l10n.teleportation.errorTeleportHistoryEntryWorldUnavailable("survival"))
        verifyNoInteractions(teleporter)
    }

    private fun world(
        id: UUID,
        name: String,
    ) = mock<World>().also {
        whenever(it.uid).thenReturn(id)
        whenever(it.name).thenReturn(name)
        whenever(server.getWorld(id)).thenReturn(it)
    }

    private fun Component.clickEvents(): List<ClickEvent> = listOfNotNull(clickEvent()) + children().flatMap { it.clickEvents() }

    private fun execute(input: String) {
        dispatcher.execute(input, source)
    }
}
