package com.projectcitybuild.pcbridge.shared.teleportation

import com.projectcitybuild.pcbridge.shared.teleportation.exceptions.SafeDestinationNotFoundException
import com.projectcitybuild.pcbridge.shared.teleportation.exceptions.TeleportDestinationRejectedException
import com.projectcitybuild.pcbridge.shared.teleportation.exceptions.TeleportFailedException
import com.projectcitybuild.pcbridge.shared.teleportation.storage.TeleportHistoryStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.bukkit.Chunk
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.concurrent.CompletableFuture

class PlayerTeleporterTest {
    private val observed = mutableListOf<Pair<Location, Location>>()

    @Test
    fun `loads the destination chunk before resolving safe y and teleporting`() = runBlocking {
        val fixture = fixture()
        val sequence = mutableListOf<String>()
        whenever(fixture.world.getChunkAtAsyncUrgently(fixture.destination)).thenAnswer {
            sequence += "chunk"
            CompletableFuture.completedFuture(mock<Chunk>())
        }
        whenever(fixture.world.isChunkLoaded(1, -1)).thenReturn(true)
        whenever(fixture.safeYLocationFinder.findY(fixture.world, 16, -1)).thenAnswer {
            sequence += "safe-y"
            70
        }
        whenever(fixture.player.teleportAsync(any<Location>(), eq(TeleportCause.PLUGIN))).thenAnswer {
            sequence += "teleport"
            CompletableFuture.completedFuture(true)
        }

        fixture.teleporter.move(
            fixture.player,
            fixture.destination,
            options = PlayerTeleporter.TeleportOptions(
                adjustYForSafety = true,
                playSound = false,
                recordHistory = false,
            ),
        )

        assertEquals(listOf("chunk", "safe-y", "teleport"), sequence)
        val destination = argumentCaptor<Location>()
        verify(fixture.player).teleportAsync(destination.capture(), eq(TeleportCause.PLUGIN))
        assertEquals(70.0, destination.firstValue.y)
    }

    @Test
    fun `rejects a destination that changes before teleport starts`() = runBlocking {
        val fixture = fixture()
        whenever(fixture.world.getChunkAtAsyncUrgently(fixture.destination))
            .thenReturn(CompletableFuture.completedFuture(mock<Chunk>()))
        whenever(fixture.world.isChunkLoaded(1, -1)).thenReturn(true)
        whenever(fixture.safeYLocationFinder.findY(fixture.world, 16, -1)).thenReturn(70)

        assertThrows(TeleportDestinationRejectedException::class.java) {
            runBlocking {
                fixture.teleporter.moveValidated(
                    player = fixture.player,
                    destination = fixture.destination,
                    options = PlayerTeleporter.TeleportOptions(adjustYForSafety = true),
                    validateDestination = { false },
                )
            }
        }

        verify(fixture.player, never()).teleportAsync(any<Location>(), any<TeleportCause>())
    }

    @Test
    fun `does not teleport when the loaded destination has no safe landing`() = runBlocking {
        val fixture = fixture()
        whenever(fixture.world.getChunkAtAsyncUrgently(fixture.destination))
            .thenReturn(CompletableFuture.completedFuture(mock<Chunk>()))
        whenever(fixture.world.isChunkLoaded(1, -1)).thenReturn(true)
        whenever(fixture.safeYLocationFinder.findY(fixture.world, 16, -1)).thenReturn(null)

        assertThrows(SafeDestinationNotFoundException::class.java) {
            runBlocking {
                fixture.teleporter.move(
                    fixture.player,
                    fixture.destination,
                    options = PlayerTeleporter.TeleportOptions(adjustYForSafety = true),
                )
            }
        }

        verify(fixture.player, never()).teleportAsync(any<Location>(), any<TeleportCause>())
    }

    @Test
    fun `maintains destination y when safety adjustment is disabled`() = runBlocking {
        val fixture = fixture()
        whenever(fixture.player.teleportAsync(any<Location>(), eq(TeleportCause.PLUGIN)))
            .thenReturn(CompletableFuture.completedFuture(true))

        fixture.teleporter.move(
            fixture.player,
            fixture.destination,
            options = PlayerTeleporter.TeleportOptions(
                preloadDestinationChunk = false,
                adjustYForSafety = false,
                playSound = false,
                recordHistory = false,
            ),
        )

        val destination = argumentCaptor<Location>()
        verify(fixture.player).teleportAsync(destination.capture(), eq(TeleportCause.PLUGIN))
        assertEquals(fixture.destination.y, destination.firstValue.y)
        verify(fixture.safeYLocationFinder, never()).findY(any(), any(), any())
    }

    @Test
    fun `plays teleport sound at the actual safe destination`() = runBlocking {
        val fixture = fixture()
        val finalLocation = Location(fixture.world, 16.5, 70.0, -0.5)
        whenever(fixture.player.location)
            .thenReturn(Location(fixture.world, 0.0, 64.0, 0.0), finalLocation)
        whenever(fixture.world.getChunkAtAsyncUrgently(fixture.destination))
            .thenReturn(CompletableFuture.completedFuture(mock<Chunk>()))
        whenever(fixture.world.isChunkLoaded(1, -1)).thenReturn(true)
        whenever(fixture.safeYLocationFinder.findY(fixture.world, 16, -1)).thenReturn(70)
        whenever(fixture.player.teleportAsync(any<Location>(), eq(TeleportCause.PLUGIN)))
            .thenReturn(CompletableFuture.completedFuture(true))

        fixture.teleporter.move(
            fixture.player,
            fixture.destination,
            options = PlayerTeleporter.TeleportOptions(
                adjustYForSafety = true,
                snapToBlockCenter = true,
                recordHistory = false,
            ),
        )

        val destination = argumentCaptor<Location>()
        verify(fixture.player).teleportAsync(destination.capture(), eq(TeleportCause.PLUGIN))
        assertEquals(finalLocation, destination.firstValue, "Only x and z must be in the center of the block")
        verify(fixture.world).playSound(eq(finalLocation), any<String>(), any(), any())
    }

    @Test
    fun `records where the player was before and is after the teleport`() = runBlocking {
        val fixture = fixture()
        var location = Location(fixture.world, 0.0, 64.0, 0.0)
        val movedDuringChunkLoad = Location(fixture.world, 3.0, 64.0, 0.0)
        val movedByWorldBorder = Location(fixture.world, 10.0, 70.0, 0.0)
        whenever(fixture.player.location).thenAnswer { location }
        whenever(fixture.world.getChunkAtAsyncUrgently(fixture.destination)).thenAnswer {
            location = movedDuringChunkLoad
            CompletableFuture.completedFuture(mock<Chunk>())
        }
        whenever(fixture.world.isChunkLoaded(1, -1)).thenReturn(true)
        whenever(fixture.player.teleportAsync(any<Location>(), any<TeleportCause>())).thenAnswer {
            location = movedByWorldBorder
            CompletableFuture.completedFuture(true)
        }

        fixture.teleporter.move(fixture.player, fixture.destination)

        verify(fixture.recorder).record(fixture.player, movedDuringChunkLoad, movedByWorldBorder)
    }

    @Test
    fun `does not record a teleport that fails or that must not be in the history`() = runBlocking {
        val fixture = fixture()
        val options = PlayerTeleporter.TeleportOptions(preloadDestinationChunk = false)
        whenever(fixture.player.teleportAsync(any<Location>(), any<TeleportCause>()))
            .thenReturn(CompletableFuture.completedFuture(false), CompletableFuture.completedFuture(true))

        assertThrows(TeleportFailedException::class.java) {
            runBlocking { fixture.teleporter.move(fixture.player, fixture.destination, options = options) }
        }
        fixture.teleporter.move(fixture.player, fixture.destination, options = options.copy(recordHistory = false))

        verify(fixture.recorder, never()).record(any(), any(), any())
    }

    @Test
    fun `a teleport is successful when it cannot be recorded`() = runBlocking {
        val fixture = fixture()
        whenever(fixture.player.teleportAsync(any<Location>(), any<TeleportCause>()))
            .thenReturn(CompletableFuture.completedFuture(true))
        whenever(fixture.recorder.record(any(), any(), any())).thenThrow(IllegalStateException("database is locked"))

        fixture.teleporter.move(
            fixture.player,
            fixture.destination,
            options = PlayerTeleporter.TeleportOptions(preloadDestinationChunk = false),
        )

        verify(fixture.recorder).record(any(), any(), any())
    }

    @Test
    fun `propagates cancellation from the asynchronous teleport operation`() {
        val fixture = fixture()
        whenever(fixture.player.teleportAsync(any<Location>(), any<TeleportCause>()))
            .thenReturn(CompletableFuture<Boolean>().also { it.cancel(false) })

        assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            runBlocking {
                fixture.teleporter.move(
                    fixture.player,
                    fixture.destination,
                    options = PlayerTeleporter.TeleportOptions(
                        preloadDestinationChunk = false,
                        playSound = false,
                    ),
                )
            }
        }
    }

    @Test
    fun `other players do not get an effect for a teleport without a sound`() = runBlocking {
        val fixture = fixture()
        val from = fixture.player.location
        whenever(fixture.player.teleportAsync(any<Location>(), any<TeleportCause>()))
            .thenReturn(CompletableFuture.completedFuture(true))

        listOf(false, true).forEach { playSound ->
            fixture.teleporter.move(
                fixture.player,
                fixture.destination,
                options = PlayerTeleporter.TeleportOptions(preloadDestinationChunk = false, playSound = playSound),
            )
            // An observer that fails does not stop the teleport or the other observers.
            assertEquals(if (playSound) listOf(from to from) else emptyList(), observed)
        }
    }

    private fun fixture(): Fixture {
        val world = mock<World>()
        val server = mock<Server>()
        val player = mock<Player>()
        val worldId = UUID.randomUUID()
        val destination = Location(world, 16.25, 0.0, -0.75)
        whenever(world.uid).thenReturn(worldId)
        whenever(server.getWorld(worldId)).thenReturn(world)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.location).thenReturn(Location(world, 0.0, 64.0, 0.0))
        val safeYLocationFinder = mock<SafeYLocationFinder>()
        val recorder = mock<TeleportRecorder>()
        val teleporter = PlayerTeleporter(
            safeYLocationFinder,
            mock<TeleportHistoryStorage>(),
            recorder,
            server,
            Dispatchers.Unconfined,
            observers = listOf(
                TeleportObserver { _, _, _ -> error("Broken observer") },
                TeleportObserver { _, from, to -> observed.add(from to to) },
            ),
        )
        return Fixture(world, player, destination, safeYLocationFinder, recorder, teleporter)
    }

    private data class Fixture(
        val world: World,
        val player: Player,
        val destination: Location,
        val safeYLocationFinder: SafeYLocationFinder,
        val recorder: TeleportRecorder,
        val teleporter: PlayerTeleporter,
    )
}
