package com.projectcitybuild.pcbridge.features.audit.commands.hooks

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandActorType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandExecutionOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
import com.projectcitybuild.pcbridge.features.audit.domain.services.CommandExecutionAuditService
import com.projectcitybuild.pcbridge.runtime.state.data.OpElevation
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.Session
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.command.BlockCommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.server.ServerCommandEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class CommandExecutionAuditListenerTest {
    @Test
    fun `player command records OP state and active elevation id`() = runTest {
        val uuid = UUID.randomUUID()
        val now = Instant.now()
        val player = mock(Player::class.java)
        val world = mock(World::class.java)
        val worldUUID = UUID.randomUUID()
        val event = mock(PlayerCommandPreprocessEvent::class.java)
        val session = mock(SessionStore::class.java)
        val service = mock(CommandExecutionAuditService::class.java)
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOp).thenReturn(true)
        whenever(world.uid).thenReturn(worldUUID)
        whenever(player.location).thenReturn(Location(world, 12.5, 64.0, -8.25, 180.0f, 30.0f))
        whenever(event.player).thenReturn(player)
        whenever(event.message).thenReturn("/minecraft:time set day")
        whenever(session.state).thenReturn(
            Session(
                players = mapOf(
                    uuid to PlayerSession(
                        synced = PlayerSyncedState.Valid(
                            opElevation = OpElevation(
                                id = 82,
                                playerId = 19,
                                reason = "testing",
                                startedAt = now.minusSeconds(30),
                                endsAt = now.plusSeconds(300),
                            ),
                        ),
                        connectedAt = LocalDateTime.now(),
                    ),
                ),
            ),
        )

        CommandExecutionAuditListener(session, service).onPlayerCommand(event)

        val captured = argumentCaptor<MinecraftCommandExecutionAuditStoreRequestEventsInner>()
        verify(service).record(captured.capture())
        assertEquals(uuid.toString(), captured.firstValue.playerUuid)
        assertEquals(82, captured.firstValue.elevationId)
        assertEquals(worldUUID, captured.firstValue.worldUuid)
        assertEquals(CommandActorType.player, captured.firstValue.actorType)
        assertEquals("time", captured.firstValue.commandRoot)
        assertEquals("minecraft:time set day", captured.firstValue.commandInput)
        assertEquals(12.5, captured.firstValue.x)
        assertEquals(64.0, captured.firstValue.y)
        assertEquals(-8.25, captured.firstValue.z)
        assertEquals(30.0, captured.firstValue.pitch)
        assertEquals(180.0, captured.firstValue.yaw)
        assertTrue(captured.firstValue.wasOp)
        assertEquals(CommandExecutionOutcome.unknown, captured.firstValue.outcome)
    }

    @Test
    fun `console command has no player or elevation and captures non OP state`() = runTest {
        val sender = mock(ConsoleCommandSender::class.java)
        val event = mock(ServerCommandEvent::class.java)
        val session = mock(SessionStore::class.java)
        val service = mock(CommandExecutionAuditService::class.java)
        whenever(sender.isOp).thenReturn(false)
        whenever(event.sender).thenReturn(sender)
        whenever(event.command).thenReturn("say hello")
        whenever(session.state).thenReturn(Session())

        CommandExecutionAuditListener(session, service).onServerCommand(event)

        val captured = argumentCaptor<MinecraftCommandExecutionAuditStoreRequestEventsInner>()
        verify(service).record(captured.capture())
        assertNull(captured.firstValue.playerUuid)
        assertNull(captured.firstValue.elevationId)
        assertNull(captured.firstValue.worldUuid)
        assertNull(captured.firstValue.x)
        assertNull(captured.firstValue.y)
        assertNull(captured.firstValue.z)
        assertNull(captured.firstValue.pitch)
        assertNull(captured.firstValue.yaw)
        assertEquals(CommandActorType.console, captured.firstValue.actorType)
        assertFalse(captured.firstValue.wasOp)
        assertEquals("say", captured.firstValue.commandRoot)
    }

    @Test
    fun `repeated identical command block execution is suppressed`() = runTest {
        val sender = mock(BlockCommandSender::class.java)
        val block = mock(Block::class.java)
        val world = mock(World::class.java)
        val event = mock(ServerCommandEvent::class.java)
        val session = mock(SessionStore::class.java)
        val service = mock(CommandExecutionAuditService::class.java)
        whenever(sender.block).thenReturn(block)
        whenever(block.world).thenReturn(world)
        whenever(block.x).thenReturn(1)
        whenever(block.y).thenReturn(2)
        whenever(block.z).thenReturn(3)
        whenever(world.uid).thenReturn(UUID.randomUUID())
        whenever(event.sender).thenReturn(sender)
        whenever(event.command).thenReturn("say hello")

        val listener = CommandExecutionAuditListener(session, service)
        listener.onServerCommand(event)
        listener.onServerCommand(event)

        verify(service, times(1)).record(org.mockito.kotlin.any())
    }

    @Test
    fun `player commands are never suppressed`() = runTest {
        val player = mock(Player::class.java)
        val event = mock(PlayerCommandPreprocessEvent::class.java)
        val session = mock(SessionStore::class.java)
        val service = mock(CommandExecutionAuditService::class.java)
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(event.player).thenReturn(player)
        whenever(event.message).thenReturn("/say hello")
        whenever(session.state).thenReturn(Session())
        val listener = CommandExecutionAuditListener(session, service)

        listener.onPlayerCommand(event)
        listener.onPlayerCommand(event)

        verify(service, times(2)).record(org.mockito.kotlin.any())
    }

    @Test
    fun `console commands are never suppressed`() = runTest {
        val sender = mock(ConsoleCommandSender::class.java)
        val event = mock(ServerCommandEvent::class.java)
        val session = mock(SessionStore::class.java)
        val service = mock(CommandExecutionAuditService::class.java)
        whenever(event.sender).thenReturn(sender)
        whenever(event.command).thenReturn("say hello")
        val listener = CommandExecutionAuditListener(session, service)

        listener.onServerCommand(event)
        listener.onServerCommand(event)

        verify(service, times(2)).record(org.mockito.kotlin.any())
    }

    @Test
    fun `expired elevation is not associated with a later command`() = runTest {
        val uuid = UUID.randomUUID()
        val player = mock(Player::class.java)
        val event = mock(PlayerCommandPreprocessEvent::class.java)
        val session = mock(SessionStore::class.java)
        val service = mock(CommandExecutionAuditService::class.java)
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOp).thenReturn(false)
        whenever(event.player).thenReturn(player)
        whenever(event.message).thenReturn("/help")
        whenever(session.state).thenReturn(
            Session(
                players = mapOf(
                    uuid to PlayerSession(
                        synced = PlayerSyncedState.Valid(
                            opElevation = OpElevation(
                                id = 82,
                                playerId = 19,
                                reason = "testing",
                                startedAt = Instant.now().minusSeconds(300),
                                endsAt = Instant.now().minusSeconds(30),
                            ),
                        ),
                        connectedAt = LocalDateTime.now(),
                    ),
                ),
            ),
        )

        CommandExecutionAuditListener(session, service).onPlayerCommand(event)

        val captured = argumentCaptor<MinecraftCommandExecutionAuditStoreRequestEventsInner>()
        verify(service).record(captured.capture())
        assertNull(captured.firstValue.elevationId)
    }

    @Test
    fun `sanitizer normalizes root and removes sensitive command arguments`() {
        assertEquals(
            SanitizedCommand("code", "code <redacted>", wasRedacted = true),
            sanitizeCommandInput("/code A1B2C3"),
        )
        assertEquals(
            SanitizedCommand("login", "login <redacted>", wasRedacted = true),
            sanitizeCommandInput("login --******"),
        )
        assertEquals(
            SanitizedCommand("say", "say password=<redacted>", wasRedacted = true),
            sanitizeCommandInput("say password=secret"),
        )
    }
}
