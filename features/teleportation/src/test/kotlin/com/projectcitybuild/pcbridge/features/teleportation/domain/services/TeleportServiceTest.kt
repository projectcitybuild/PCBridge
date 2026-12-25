package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.permissions.PermissionNode
import com.projectcitybuild.pcbridge.features.teleportation.FakeMinecraftDispatcher
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportFlags
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportRequest
import com.projectcitybuild.pcbridge.features.teleportation.domain.repositories.TeleportModeRepository
import com.projectcitybuild.pcbridge.features.teleportation.domain.storage.TeleportHistoryStorage
import com.projectcitybuild.pcbridge.features.teleportation.domain.validation.TeleportValidator
import com.projectcitybuild.pcbridge.platform.paper.cooldowns.Cooldown
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.platform.paper.teleportation.PlayerTeleporter
import com.projectcitybuild.pcbridge.platform.paper.teleportation.exceptions.SafeDestinationNotFoundException
import com.projectcitybuild.pcbridge.platform.paper.teleportation.exceptions.TeleportFailedException
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TeleportServiceTest {
    private val server = mock<Server>()
    private val plugin = mock<JavaPlugin>()
    private val timer = mock<SpigotTimer>()
    private val playerTeleporter = mock<PlayerTeleporter>()
    private val historyStorage = mock<TeleportHistoryStorage>()

    // A location has only a weak reference to its world
    private val world = mock<World>()
    private val cooldown = mock<Cooldown>()
    private val findRandomLocation = mock<FindRandomLocation>()
    private val validator = TeleportValidator()
    private val requests = TeleportRequestService()
    private val teleportModes = mock<TeleportModeRepository>().also {
        whenever(it.get(any())).thenReturn(TeleportMode.REQUEST)
    }
    private val application =
        TeleportService(
            plugin = plugin,
            server = server,
            playerTeleporter = playerTeleporter,
            historyStorage = historyStorage,
            validator = validator,
            requestService = requests,
            timer = timer,
            cooldown = cooldown,
            findRandomLocation = findRandomLocation,
            teleportModes = teleportModes,
        )

    @Test
    fun `top and jump require their own permissions`() = runBlocking {
        val player = player("Steve")

        application.top(player)
        application.jump(player)

        verify(player, times(2)).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `top moves to the safe surface of the current column`() = runBlocking {
        val player = player("Steve", TeleportationPermissions.TOP)
        val location = Location(world, 1.2, 20.0, 3.7)
        whenever(player.location).thenReturn(location)

        application.top(player)

        verify(playerTeleporter).move(
            eq(player),
            eq(location),
            eq(TeleportCause.COMMAND),
            eq(
                PlayerTeleporter.TeleportOptions(
                    adjustYForSafety = true,
                    snapToBlockCenter = true,
                    playSound = false,
                ),
            ),
        )
    }

    @Test
    fun `jump moves on top of the block in sight`() = runBlocking {
        val player = player("Steve", TeleportationPermissions.JUMP)
        whenever(player.location).thenReturn(Location(world, 0.0, 64.0, 0.0, 90f, 10f))
        val block = targetBlock(Material.STONE)
        whenever(player.getTargetBlockExact(256, FluidCollisionMode.ALWAYS)).thenReturn(block)

        application.jump(player)

        verify(playerTeleporter).move(
            eq(player),
            eq(Location(world, 10.5, 71.0, -3.5, 90f, 10f)),
            eq(TeleportCause.COMMAND),
            eq(PlayerTeleporter.TeleportOptions(raiseAboveTerrain = true, playSound = false)),
        )
    }

    @Test
    fun `jump refuses a hazardous block or no block`() = runBlocking {
        val player = player("Steve", TeleportationPermissions.JUMP)
        val lava = targetBlock(Material.LAVA)
        whenever(player.getTargetBlockExact(256, FluidCollisionMode.ALWAYS)).thenReturn(lava, null)

        application.jump(player)
        application.jump(player)

        verify(player).sendMessage(l10n.teleportation.errorCouldNotFindSafeLocation)
        verify(player).sendMessage(l10n.teleportation.errorNoBlockInSight)
        verifyNoInteractions(playerTeleporter)
    }

    private fun targetBlock(type: Material) = mock<Block>().also {
        whenever(it.type).thenReturn(type)
        whenever(it.world).thenReturn(world)
        whenever(it.x).thenReturn(10)
        whenever(it.y).thenReturn(70)
        whenever(it.z).thenReturn(-4)
    }

    @Test
    fun `random teleport requires its permission before searching`() = runBlocking {
        val player = player("Steve")

        application.random(player)

        verify(player).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(cooldown, findRandomLocation, playerTeleporter)
    }

    @Test
    fun `random teleport uses the shared movement path and reports the destination`() = runBlocking {
        val world = mock<World>()
        val player = player("Steve", TeleportationPermissions.RANDOM)
        val candidate = Location(world, 12.0, 0.0, -8.0)
        val destination = Location(world, 12.5, 64.0, -8.5)
        whenever(player.location).thenReturn(destination)
        whenever(findRandomLocation.candidates(player, attempts = 5)).thenReturn(listOf(candidate))

        application.random(player)

        verify(cooldown).throttle(5.seconds, player, "rtp")
        verify(player).sendMessage(l10n.teleportation.searchingForSafeLocation)
        verify(playerTeleporter).move(
            eq(player),
            eq(candidate),
            eq(TeleportCause.COMMAND),
            eq(
                PlayerTeleporter.TeleportOptions(
                    adjustYForSafety = true,
                    snapToBlockCenter = true,
                    playSound = false,
                ),
            ),
        )
        verify(player).sendMessage(l10n.teleportation.teleportedToCoordinate(12, 64, -8))
    }

    @Test
    fun `random teleport tries the next candidate when a location is not safe`() = runBlocking {
        val world = mock<World>()
        val player = player("Steve", TeleportationPermissions.RANDOM)
        val unsafe = Location(world, 1.0, 0.0, 1.0)
        val safe = Location(world, 2.0, 0.0, 2.0)
        whenever(player.location).thenReturn(Location(world, 2.5, 64.0, 2.5))
        whenever(findRandomLocation.candidates(player, attempts = 5)).thenReturn(listOf(unsafe, safe))
        whenever(playerTeleporter.move(any(), eq(unsafe), any(), any()))
            .thenAnswer { throw SafeDestinationNotFoundException("unsafe") }

        application.random(player)

        verify(playerTeleporter).move(eq(player), eq(safe), any(), any())
        verify(player).sendMessage(l10n.teleportation.teleportedToCoordinate(2, 64, 2))
        verify(player, never()).sendMessage(l10n.teleportation.errorCouldNotFindSafeLocation)
    }

    @Test
    fun `a request that nobody answers expires and tells both players`() = runTest {
        val (service, realTimer) = serviceWithVirtualTime()
        val requester = onlinePlayer("Steve", TeleportationPermissions.REQUEST)
        val target = onlinePlayer("Alex")

        service.to(requester, target)
        advanceTimeBy(61.seconds)
        runCurrent()

        verify(requester).sendMessage(l10n.teleportation.teleportRequestSentExpired(target.name))
        verify(target).sendMessage(l10n.teleportation.teleportRequestExpired(requester.name))
        service.accept(target, requesterId = null)
        verifyNoInteractions(playerTeleporter)
        realTimer.shutdown()
    }

    @Test
    fun `an answered request does not expire later`() = runTest {
        val (service, realTimer) = serviceWithVirtualTime()
        val requester = onlinePlayer("Steve", TeleportationPermissions.REQUEST)
        val target = onlinePlayer("Alex")

        service.to(requester, target)
        service.deny(target, requester.uniqueId)
        advanceTimeBy(61.seconds)
        runCurrent()

        verify(requester, never()).sendMessage(l10n.teleportation.teleportRequestSentExpired(target.name))
        verify(target, never()).sendMessage(l10n.teleportation.teleportRequestExpired(requester.name))
        realTimer.shutdown()
    }

    @Test
    fun `random teleport reports failure when no candidates are available`() = runBlocking {
        val player = player("Steve", TeleportationPermissions.RANDOM)
        whenever(findRandomLocation.candidates(player, attempts = 5)).thenReturn(emptyList())

        application.random(player)

        verify(player).sendMessage(l10n.teleportation.errorCouldNotFindSafeLocation)
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `force and silent flags require their dedicated permissions`() = runBlocking {
        val requester = player("Steve", TeleportationPermissions.REQUEST)
        val target = player("Alex")

        application.to(requester, target, TeleportFlags(force = true, silent = true))

        verify(requester).sendMessage(l10n.teleportation.errorTeleportPermission)
        verify(target, never()).sendMessage(any<Component>())
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `silent force teleport keeps sender result and suppresses destination notice`() = runBlocking {
        val requester =
            player(
                "Steve",
                TeleportationPermissions.REQUEST,
                TeleportationPermissions.FORCE,
                TeleportationPermissions.SILENT,
            )
        val target = player("Alex")
        whenever(target.location).thenReturn(Location(mock<World>(), 10.0, 70.0, 20.0))

        application.to(requester, target, TeleportFlags(force = true, silent = true))

        verify(playerTeleporter).move(
            eq(requester),
            any<Location>(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        verify(requester).sendMessage(any<Component>())
        verify(target, never()).sendMessage(any<Component>())
    }

    @Test
    fun `accepting one incoming request triggers only one teleport`() = runBlocking {
        val target = player("Alex")
        val requester = player("Steve")
        val requesterId = requester.uniqueId
        val targetId = target.uniqueId
        requests.create(requesterId, requester.name, targetId, target.name, silent = false)
        whenever(server.getPlayer(requesterId)).thenReturn(requester)
        whenever(target.location).thenReturn(Location(mock<World>(), 10.0, 70.0, 20.0))

        application.accept(target, requesterId = null)
        application.accept(target, requesterId = null)

        verify(playerTeleporter).move(
            eq(requester),
            any<Location>(),
            eq(TeleportCause.COMMAND),
            any(),
        )
    }

    @Test
    fun `to and here commands create consent requests in the correct directions`() = runBlocking {
        val requester = player("Steve", TeleportationPermissions.REQUEST)
        val target = player("Alex")
        val hereRequester = player("Casey", TeleportationPermissions.OTHERS)
        val hereTarget = player("Devon")
        val requesterLocation = Location(world, 1.0, 64.0, 1.0)
        whenever(server.getPlayer(requester.uniqueId)).thenReturn(requester)
        whenever(server.getPlayer(hereRequester.uniqueId)).thenReturn(hereRequester)
        whenever(requester.location).thenReturn(requesterLocation)
        whenever(hereRequester.location).thenReturn(requesterLocation)

        application.to(requester, target)
        application.here(hereRequester, hereTarget)

        val toRequest = requests.takeIncoming(target.uniqueId, requester.uniqueId)
            as TeleportRequestService.TakeResult.Taken
        val hereRequest = requests.takeIncoming(hereTarget.uniqueId, hereRequester.uniqueId)
            as TeleportRequestService.TakeResult.Taken
        assertEquals(TeleportRequest.Direction.TO, toRequest.request.direction)
        assertEquals(TeleportRequest.Direction.HERE, hereRequest.request.direction)

        requests.createHere(
            requesterId = hereRequester.uniqueId,
            requesterName = hereRequester.name,
            targetId = hereTarget.uniqueId,
            targetName = hereTarget.name,
            silent = false,
        )
        application.accept(hereTarget, hereRequester.uniqueId)

        val destination = argumentCaptor<Location>()
        verify(playerTeleporter).move(
            eq(hereTarget),
            destination.capture(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        assertEquals(requesterLocation.world, destination.firstValue.world)
        assertEquals(requesterLocation.x, destination.firstValue.x)
        verify(hereRequester).sendMessage(l10n.teleportation.teleportReceived(hereTarget.name))
    }

    @Test
    fun `send requests the selected player to teleport to the destination`() = runBlocking {
        val world = mock<World>()
        val operator = player("Staff", TeleportationPermissions.OTHERS, TeleportationPermissions.SILENT)
        val selected = player("Alex")
        val target = player("Casey")
        val targetLocation = Location(world, 5.0, 70.0, 5.0)
        whenever(server.getPlayer(target.uniqueId)).thenReturn(target)
        whenever(target.location).thenReturn(targetLocation)

        application.send(operator, selected, target, TeleportFlags(silent = true))

        verifyNoInteractions(playerTeleporter)
        verify(selected).sendMessage(l10n.teleportation.teleportSendRequestReceived(operator.name, target.name))
        verify(target, never()).sendMessage(any<Component>())

        application.accept(selected, target.uniqueId)

        val destination = argumentCaptor<Location>()
        verify(playerTeleporter).move(
            eq(selected),
            destination.capture(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        assertSame(world, destination.firstValue.world)
        assertEquals(targetLocation.x, destination.firstValue.x)
        verify(target, never()).sendMessage(l10n.teleportation.teleportReceived(selected.name))
    }

    @Test
    fun `send reports the result to the staff member and does not use the request of the destination`() = runBlocking {
        val operator = onlinePlayer("Staff", TeleportationPermissions.OTHERS)
        val selected = onlinePlayer("Alex")
        val destination = onlinePlayer("Casey", TeleportationPermissions.REQUEST)
        val other = onlinePlayer("Devon")
        whenever(destination.location).thenReturn(Location(mock<World>(), 5.0, 70.0, 5.0))

        application.send(operator, selected, destination)
        application.to(destination, other)
        verify(destination, never()).sendMessage(l10n.teleportation.errorTeleportRequestPending)

        application.accept(selected, operator.uniqueId)

        verify(playerTeleporter).move(eq(selected), any(), any(), any())
        verify(operator).sendMessage(l10n.teleportation.teleportOperationSucceeded(selected.name, destination.name))
        verify(destination).sendMessage(l10n.teleportation.teleportReceived(selected.name))
    }

    @Test
    fun `the console can send a player, and receives the answer`() = runBlocking {
        val console = mock<ConsoleCommandSender>()
        whenever(console.name).thenReturn("CONSOLE")
        whenever(console.hasPermission(any<String>())).thenReturn(true)
        whenever(server.consoleSender).thenReturn(console)
        val selected = onlinePlayer("Alex")
        val destination = onlinePlayer("Casey")

        application.send(console, selected, destination)
        // The button uses the destination, because a command cannot have the name of the console.
        application.deny(selected, destination.uniqueId)

        verify(console).sendMessage(l10n.teleportation.teleportRequestWasDenied(selected.name))
        verify(selected).sendMessage(l10n.teleportation.teleportRequestDenied("CONSOLE"))
        verify(destination, never()).sendMessage(any<Component>())
    }

    @Test
    fun `a staff member who sends a player to themselves receives one error`() = runBlocking {
        val operator = onlinePlayer("Staff", TeleportationPermissions.OTHERS)
        val selected = onlinePlayer("Alex")

        application.send(operator, selected, operator)
        application.send(operator, selected, operator)

        verify(selected).sendMessage(l10n.teleportation.teleportHereRequestReceived(operator.name))
        verify(operator).sendMessage(l10n.teleportation.errorTeleportRequestPending)
    }

    @Test
    fun `send force requires force permission and moves only when authorized`() = runBlocking {
        val target = player("Casey")
        val targetLocation = Location(mock<World>(), 5.0, 70.0, 5.0)
        whenever(target.location).thenReturn(targetLocation)
        val selected = player("Alex")
        val unauthorized = player("Staff", TeleportationPermissions.OTHERS)

        application.send(unauthorized, selected, target, TeleportFlags(force = true))

        verify(unauthorized).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(playerTeleporter)

        val authorized = player("Admin", TeleportationPermissions.OTHERS, TeleportationPermissions.FORCE)
        application.send(authorized, selected, target, TeleportFlags(force = true))

        verify(playerTeleporter).move(
            eq(selected),
            any<Location>(),
            eq(TeleportCause.COMMAND),
            any(),
        )
    }

    @Test
    fun `all requests every other online player to teleport to the destination`() = runBlocking {
        val operator = player("Staff", TeleportationPermissions.ALL)
        val target = player("Target")
        val first = player("Alex")
        val second = player("Casey")
        val targetLocation = Location(mock<World>(), 5.0, 70.0, 5.0)
        whenever(target.location).thenReturn(targetLocation)
        whenever(server.onlinePlayers).thenReturn(listOf(target, first, second))
        whenever(server.getPlayer(target.uniqueId)).thenReturn(target)

        application.all(operator, target)

        verifyNoInteractions(playerTeleporter)
        application.accept(first, target.uniqueId)
        application.accept(second, target.uniqueId)

        val destinations = argumentCaptor<Location>()
        verify(playerTeleporter, times(2)).move(
            any(),
            destinations.capture(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        assertEquals(2, destinations.allValues.size)
        destinations.allValues.forEach { destination ->
            assertEquals(targetLocation.world, destination.world)
            assertEquals(targetLocation.x, destination.x)
        }
    }

    @Test
    fun `all force requires force permission and moves every other online player`() = runBlocking {
        val target = player("Target")
        val first = player("Alex")
        val second = player("Casey")
        whenever(target.location).thenReturn(Location(mock<World>(), 5.0, 70.0, 5.0))
        whenever(server.onlinePlayers).thenReturn(listOf(target, first, second))
        val unauthorized = player("Staff", TeleportationPermissions.ALL)

        application.all(unauthorized, target, TeleportFlags(force = true))

        verify(unauthorized).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(playerTeleporter)

        val authorized = player("Admin", TeleportationPermissions.ALL, TeleportationPermissions.FORCE)
        application.all(authorized, target, TeleportFlags(force = true))

        verify(playerTeleporter, times(2)).move(
            any(),
            any<Location>(),
            eq(TeleportCause.COMMAND),
            any(),
        )
    }

    @Test
    fun `force here requires force permission in addition to staff permission`() = runBlocking {
        val operator = player("Steve", TeleportationPermissions.OTHERS)
        val target = player("Alex")

        application.here(operator, target, TeleportFlags(force = true))

        verify(operator).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `force here keeps the canonical staff operation and shared movement path`() = runBlocking {
        val operator = player("Steve", TeleportationPermissions.OTHERS, TeleportationPermissions.FORCE)
        val target = player("Alex")
        val operatorLocation = Location(mock<World>(), 5.0, 70.0, 5.0)
        whenever(operator.location).thenReturn(operatorLocation)

        application.here(operator, target, TeleportFlags(force = true))

        val destination = argumentCaptor<Location>()
        verify(playerTeleporter).move(
            eq(target),
            destination.capture(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        assertEquals(operatorLocation.world, destination.firstValue.world)
        assertEquals(operatorLocation.x, destination.firstValue.x)
    }

    @Test
    fun `a failed teleport is reported once to each player who takes part`() = runBlocking {
        val staff = onlinePlayer(
            "Staff",
            TeleportationPermissions.OTHERS,
            TeleportationPermissions.FORCE,
            TeleportationPermissions.BACK,
            TeleportationPermissions.BACK_OTHERS,
        )
        val moved = onlinePlayer("Alex")
        val destination = onlinePlayer("Casey")
        val location = Location(mock<World>(), 5.0, 70.0, 5.0)
        listOf(staff, destination).forEach { whenever(it.location).thenReturn(location) }
        whenever(historyStorage.retrieve(any())).thenReturn(TeleportHistoryStorage.Lookup.Found(location))
        whenever(playerTeleporter.move(any(), any(), any(), any()))
            .thenAnswer { throw TeleportFailedException("failure") }
        val force = TeleportFlags(force = true)

        application.here(staff, moved, force)
        application.send(staff, moved, destination, force)
        application.back(staff, moved)
        verify(staff, times(3)).sendMessage(l10n.teleportation.errorTeleportFailed)
        verify(moved, times(3)).sendMessage(l10n.teleportation.errorTeleportFailed)

        application.back(staff, staff)
        verify(staff, times(4)).sendMessage(l10n.teleportation.errorTeleportFailed)
    }

    @Test
    fun `a failure after an accepted request is reported to both players`() = runBlocking {
        val requester = onlinePlayer("Steve")
        val target = onlinePlayer("Alex")
        whenever(target.location).thenReturn(Location(mock<World>(), 5.0, 70.0, 5.0))
        whenever(playerTeleporter.move(any(), any(), any(), any()))
            .thenAnswer { throw TeleportFailedException("failure") }
        requests.create(requester.uniqueId, requester.name, target.uniqueId, target.name, silent = false)

        application.accept(target, requesterId = null)

        verify(requester).sendMessage(l10n.teleportation.errorTeleportFailed)
        verify(target).sendMessage(l10n.teleportation.errorTeleportFailed)
        verify(target, never()).sendMessage(l10n.teleportation.teleportRequestAccepted(requester.name))
    }

    @Test
    fun `a player goes immediately to a target who has mode auto`() = runBlocking {
        val requester = onlinePlayer("Steve", TeleportationPermissions.REQUEST)
        val target = onlinePlayer("Alex")
        val location = Location(mock<World>(), 5.0, 70.0, 5.0)
        whenever(target.location).thenReturn(location)
        whenever(teleportModes.get(target.uniqueId)).thenReturn(TeleportMode.AUTO)

        application.to(requester, target)

        verify(playerTeleporter).move(eq(requester), eq(location), any(), any())
        verify(requester).sendMessage(l10n.teleportation.teleportCompleted(target.name))
        verify(target).sendMessage(l10n.teleportation.teleportReceived(requester.name))
        assertEquals(emptyList<TeleportRequest>(), requests.snapshot())
    }

    @Test
    fun `mode auto does not replace the request permission`() = runBlocking {
        val requester = onlinePlayer("Steve")
        val target = onlinePlayer("Alex")
        whenever(teleportModes.get(target.uniqueId)).thenReturn(TeleportMode.AUTO)

        application.to(requester, target)

        verify(requester).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `the mode of the requester has no effect`() = runBlocking {
        val requester = onlinePlayer("Steve", TeleportationPermissions.REQUEST)
        val target = onlinePlayer("Alex")
        whenever(teleportModes.get(requester.uniqueId)).thenReturn(TeleportMode.AUTO)

        application.to(requester, target)

        verify(target).sendMessage(l10n.teleportation.teleportRequestReceived(requester.name))
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `mode off refuses requests of players, but not a forced teleport`() = runBlocking {
        val requester = onlinePlayer("Steve", TeleportationPermissions.REQUEST, TeleportationPermissions.FORCE)
        val target = onlinePlayer("Alex")
        whenever(target.location).thenReturn(Location(mock<World>(), 5.0, 70.0, 5.0))
        whenever(teleportModes.get(target.uniqueId)).thenReturn(TeleportMode.OFF)

        application.to(requester, target)
        application.requestHere(requester, target)

        verify(requester, times(2)).sendMessage(l10n.teleportation.errorTeleportModeOff(target.name))
        verify(target, never()).sendMessage(any<Component>())
        assertEquals(emptyList<TeleportRequest>(), requests.snapshot())
        verifyNoInteractions(playerTeleporter)

        application.to(requester, target, TeleportFlags(force = true))
        verify(playerTeleporter).move(eq(requester), any(), any(), any())
    }

    @Test
    fun `mode auto does not let a player move the target`() = runBlocking {
        val requester = onlinePlayer("Steve", TeleportationPermissions.REQUEST, TeleportationPermissions.OTHERS)
        val target = onlinePlayer("Alex")
        whenever(teleportModes.get(target.uniqueId)).thenReturn(TeleportMode.AUTO)

        application.requestHere(requester, target)
        requests.cancel(requester.uniqueId, targetId = null)
        application.here(requester, target)

        verify(target, times(2)).sendMessage(l10n.teleportation.teleportHereRequestReceived(requester.name))
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `deny and cancel consume the canonical request state`() {
        val requester = player("Steve")
        val target = player("Alex")
        whenever(server.getPlayer(requester.uniqueId)).thenReturn(requester)
        whenever(server.getPlayer(target.uniqueId)).thenReturn(target)
        requests.create(requester.uniqueId, requester.name, target.uniqueId, target.name, silent = false)

        application.deny(target, requester.uniqueId)

        verify(target).sendMessage(l10n.teleportation.teleportRequestDenied(requester.name))
        verify(requester).sendMessage(l10n.teleportation.teleportRequestWasDenied(target.name))

        requests.create(requester.uniqueId, requester.name, target.uniqueId, target.name, silent = false)
        application.cancel(requester)

        verify(requester).sendMessage(l10n.teleportation.teleportRequestCancelled(target.name))
        verify(target).sendMessage(l10n.teleportation.teleportRequestWasCancelled(requester.name))
    }

    @Test
    fun `back tells the sender where the player is after the teleport`() = runBlocking {
        val player = onlinePlayer("Steve", TeleportationPermissions.BACK)
        whenever(world.name).thenReturn("creative")
        val saved = Location(world, 500.5, 70.0, -8.5)
        whenever(historyStorage.retrieve(player.uniqueId)).thenReturn(TeleportHistoryStorage.Lookup.Found(saved))
        // The world border moved the player
        whenever(player.location).thenReturn(Location(world, 100.5, 71.0, -8.5))

        application.back(player, player)

        verify(playerTeleporter).move(eq(player), eq(saved), any(), any())
        verify(player).sendMessage(
            l10n.teleportation.teleportBackCompleted("Steve", world = "creative", x = 100, y = 71, z = -9),
        )
    }

    @Test
    fun `back uses the permissions of the sender, not of the player who moves`() = runBlocking {
        val sender = onlinePlayer("Steve", TeleportationPermissions.BACK)
        val target = onlinePlayer("Alex", TeleportationPermissions.BACK, TeleportationPermissions.BACK_OTHERS)
        val withoutPermission = onlinePlayer("Casey")

        application.back(sender, target)
        application.back(withoutPermission, withoutPermission)

        verify(sender).sendMessage(l10n.teleportation.errorTeleportPermission)
        verify(withoutPermission).sendMessage(l10n.teleportation.errorTeleportPermission)
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `back reports missing history`() = runBlocking {
        val player = player("Steve", TeleportationPermissions.BACK)
        whenever(historyStorage.retrieve(player.uniqueId)).thenReturn(TeleportHistoryStorage.Lookup.Missing)

        application.back(player, player)

        verify(player).sendMessage(l10n.teleportation.errorTeleportHistoryMissing)
        verifyNoInteractions(playerTeleporter)
    }

    @Test
    fun `position defaults to the current world and preserves coordinate precision`() = runBlocking {
        val world = mock<World>()
        val player = player("Steve", TeleportationPermissions.POSITION)
        whenever(player.world).thenReturn(world)
        whenever(player.location).thenReturn(Location(world, 1.0, 65.0, 1.0, 30.0f, 10.0f))

        application.position(
            player = player,
            x = 12.125,
            y = 64.75,
            z = -8.625,
        )

        val destination = argumentCaptor<Location>()
        verify(playerTeleporter).move(
            eq(player),
            destination.capture(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        assertEquals(world, destination.firstValue.world)
        Assertions.assertEquals(12.125, destination.firstValue.x)
        Assertions.assertEquals(64.75, destination.firstValue.y)
        Assertions.assertEquals(-8.625, destination.firstValue.z)
        Assertions.assertEquals(30.0f, destination.firstValue.yaw)
        Assertions.assertEquals(10.0f, destination.firstValue.pitch)
    }

    @Test
    fun `position reports where the player is when a border changes the destination`() = runBlocking {
        val world = mock<World>()
        val player = player("Steve", TeleportationPermissions.POSITION)
        whenever(player.world).thenReturn(world)

        whenever(player.location).thenReturn(Location(world, 99.7, 64.0, -8.0))
        application.position(player = player, x = 500.0, y = 64.0, z = -8.0)
        verify(player).sendMessage(l10n.teleportation.teleportedToCoordinate(99, 64, -8))

        whenever(player.location).thenReturn(Location(world, 12.5, 63.9, -8.0))
        application.position(player = player, x = 12.5, y = 64.0, z = -8.0)
        verify(player).sendMessage(l10n.teleportation.teleportedToCoordinate(12.5, 64.0, -8.0))
    }

    @Test
    fun `position uses supplied yaw and pitch`() = runBlocking {
        val world = mock<World>()
        val player = player("Steve", TeleportationPermissions.POSITION)
        whenever(player.world).thenReturn(world)
        whenever(player.location).thenReturn(Location(world, 1.0, 65.0, 1.0, 30.0f, 10.0f))

        application.position(
            player = player,
            x = 12.0,
            y = 64.0,
            z = -8.0,
            yaw = 180.0f,
            pitch = -45.0f,
        )

        val destination = argumentCaptor<Location>()
        verify(playerTeleporter).move(
            eq(player),
            destination.capture(),
            eq(TeleportCause.COMMAND),
            any(),
        )
        Assertions.assertEquals(180.0f, destination.firstValue.yaw)
        Assertions.assertEquals(-45.0f, destination.firstValue.pitch)
    }

    private fun TestScope.serviceWithVirtualTime(): Pair<TeleportService, SpigotTimer> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        FakeMinecraftDispatcher.install(dispatcher)
        val realTimer = SpigotTimer(plugin, dispatcher, mock())
        val service = TeleportService(
            plugin = plugin,
            server = server,
            playerTeleporter = playerTeleporter,
            historyStorage = historyStorage,
            validator = validator,
            requestService = requests,
            timer = realTimer,
            cooldown = cooldown,
            findRandomLocation = findRandomLocation,
            teleportModes = teleportModes,
        )
        return service to realTimer
    }

    private fun onlinePlayer(
        name: String,
        vararg permissions: PermissionNode,
    ): Player {
        val player = player(name, *permissions)
        whenever(server.getPlayer(player.uniqueId)).thenReturn(player)
        return player
    }

    private fun player(
        name: String,
        vararg permissions: PermissionNode,
    ): Player {
        val player = mock<Player>()
        val id = UUID.randomUUID()
        whenever(player.name).thenReturn(name)
        whenever(player.uniqueId).thenReturn(id)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.hasPermission(any<String>())).thenReturn(false)
        doNothing().whenever(player).sendMessage(any<Component>())
        permissions.forEach { whenever(player.hasPermission(it.node)).thenReturn(true) }
        return player
    }
}
