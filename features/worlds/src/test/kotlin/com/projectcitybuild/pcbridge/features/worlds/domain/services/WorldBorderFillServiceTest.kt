package com.projectcitybuild.pcbridge.features.worlds.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.worlds.domain.data.WorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.bukkit.Chunk
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class WorldBorderFillServiceTest {
    private val worldId = UUID.randomUUID()
    private val ownerId = UUID.randomUUID()
    private val border = WorldBorder.Square(centerX = 0.0, centerZ = 0.0, radius = 40.0)
    private val chunkCount = border.geometry.chunkCoordinates().count().toLong()
    private val world = mock<World>()
    private val owner = mock<Player>()
    private val server = mock<Server>()
    private val repository = mock<WorldBorderRepository>()
    private val service = WorldBorderFillService(repository, server)

    init {
        whenever(world.uid).thenReturn(worldId)
        whenever(world.name).thenReturn("world")
        whenever(server.getWorld(worldId)).thenReturn(world)
        whenever(server.getPlayer(ownerId)).thenReturn(owner)
        whenever(repository.get(world)).thenReturn(border)
    }

    private fun ownerIsInWorld() {
        whenever(owner.uniqueId).thenReturn(ownerId)
        whenever(owner.world).thenReturn(world)
        whenever(owner.isOnline).thenReturn(true)
    }

    private fun running(checked: Long) = FillHandover.Running(
        worldId = worldId,
        ownerId = ownerId,
        chunkCountUpperBound = border.geometry.chunkCountUpperBound(),
        checked = checked,
        generated = 1,
    )

    @Test
    fun `a fill generates only the chunks that do not exist`() = runTest {
        ownerIsInWorld()
        val missing = border.geometry.chunkCoordinates().toList().take(3).toSet()
        val generated = mutableListOf<WorldBorderGeometry.ChunkCoordinate>()
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), any<Boolean>())).thenAnswer {
            val chunk = WorldBorderGeometry.ChunkCoordinate(it.getArgument(0), it.getArgument(1))
            val generate = it.getArgument<Boolean>(2)
            if (generate) generated += chunk
            CompletableFuture.completedFuture(if (generate || chunk !in missing) mock<Chunk>() else null)
        }

        service.preview(owner)
        service.confirm(owner)

        assertEquals(missing.toList(), generated)
        verify(owner).sendMessage(l10n.worlds.fillComplete(chunkCount, border.geometry.chunkCountUpperBound(), 3))
    }

    @Test
    fun `a fill does not start when the border changed after the preview`() = runTest {
        ownerIsInWorld()
        service.preview(owner)
        whenever(repository.get(world)).thenReturn(WorldBorder.Square(0.0, 0.0, radius = 10_000.0))

        service.confirm(owner)

        verify(owner).sendMessage(l10n.worlds.fillBorderChanged)
        verify(world, never()).getChunkAtAsync(any<Int>(), any<Int>(), any<Boolean>())
    }

    @Test
    fun `a second fill in the same world is refused and does not stop the first`() = runTest {
        ownerIsInWorld()
        val pending = CompletableFuture<Chunk>()
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), any<Boolean>())).thenReturn(pending)
        service.preview(owner)
        launch { service.confirm(owner) }
        advanceUntilIdle()

        service.preview(owner)
        service.confirm(owner)
        verify(owner).sendMessage(l10n.worlds.fillAlreadyRunning)

        pending.complete(mock<Chunk>())
        advanceUntilIdle()
        verify(owner).sendMessage(l10n.worlds.fillComplete(chunkCount, border.geometry.chunkCountUpperBound(), 0))
    }

    @Test
    fun `a hot reload continues a running fill and checks each chunk that remains`() = runTest {
        ownerIsInWorld()
        val requested = mutableListOf<WorldBorderGeometry.ChunkCoordinate>()
        var available = 3
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), any<Boolean>())).thenAnswer {
            requested += WorldBorderGeometry.ChunkCoordinate(it.getArgument(0), it.getArgument(1))
            if (available-- > 0) CompletableFuture.completedFuture(mock<Chunk>()) else CompletableFuture<Chunk>()
        }
        val oldEngine = WorldBorderFillHandover(service, CoroutineScopeCommandTaskExecutor(this))
        service.preview(owner)
        val job = launch { service.confirm(owner) }
        advanceUntilIdle()
        val state = requireNotNull(oldEngine.exportState())
        job.cancel()
        advanceUntilIdle()

        requested.clear()
        available = Int.MAX_VALUE
        val nextEngine = WorldBorderFillHandover(
            WorldBorderFillService(repository, server),
            CoroutineScopeCommandTaskExecutor(this),
        )
        nextEngine.restoreState(state)
        advanceUntilIdle()

        assertEquals(border.geometry.chunkCoordinates().drop(3).toList(), requested)
        verify(owner).sendMessage(l10n.worlds.fillResumed(3, border.geometry.chunkCountUpperBound(), 0))
        verify(owner).sendMessage(l10n.worlds.fillComplete(chunkCount, border.geometry.chunkCountUpperBound(), 0))
    }

    @Test
    fun `a hot reload generates the chunk that the old engine did not finish`() = runTest {
        ownerIsInWorld()
        val first = border.geometry.chunkCoordinates().first()
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), eq(false)))
            .thenReturn(CompletableFuture.completedFuture(null))
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), eq(true)))
            .thenReturn(CompletableFuture<Chunk>())
        service.preview(owner)
        val job = launch { service.confirm(owner) }
        advanceUntilIdle()
        val running = service.exportHandover().running.single()
        job.cancel()
        advanceUntilIdle()

        val generated = mutableListOf<WorldBorderGeometry.ChunkCoordinate>()
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), eq(true))).thenAnswer {
            generated += WorldBorderGeometry.ChunkCoordinate(it.getArgument(0), it.getArgument(1))
            CompletableFuture.completedFuture(mock<Chunk>())
        }
        WorldBorderFillService(repository, server).resume(running)

        assertEquals(first, generated.first())
        assertEquals(chunkCount, generated.size.toLong())
    }

    @Test
    fun `a fill cannot continue when the world has no border`() = runTest {
        whenever(repository.get(world)).thenReturn(null)

        assertEquals(false, service.resume(running(checked = 0)))
    }

    @Test
    fun `a running fill that is handed over stops without a cancel message`() = runTest {
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), eq(false)))
            .thenReturn(CompletableFuture<Chunk>())
        val job = launch { service.resume(running(checked = 5)) }
        advanceUntilIdle()

        val handover = service.exportHandover()
        job.cancel()
        advanceUntilIdle()

        assertEquals(listOf(running(checked = 5)), handover.running)
        verify(owner, never()).sendMessage(l10n.worlds.fillCancelled(5, border.geometry.chunkCountUpperBound(), 1))
    }

    @Test
    fun `a running fill that is cancelled by a player tells the owner`() = runTest {
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), eq(false)))
            .thenReturn(CompletableFuture<Chunk>())
        val job = launch { service.resume(running(checked = 5)) }
        advanceUntilIdle()

        job.cancel()
        advanceUntilIdle()

        verify(owner).sendMessage(l10n.worlds.fillCancelled(5, border.geometry.chunkCountUpperBound(), 1))
    }

    @Test
    fun `a preview continues in the next engine and can be confirmed`() = runTest {
        ownerIsInWorld()
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), any<Boolean>()))
            .thenReturn(CompletableFuture.completedFuture(mock<Chunk>()))
        service.preview(owner)
        val preview = service.exportHandover().previews.single()
        assertTrue(preview.remaining > 50.seconds)
        val next = WorldBorderFillService(repository, server)

        next.restorePreviews(listOf(preview))
        next.confirm(owner)

        verify(owner).sendMessage(l10n.worlds.fillStarted)
        verify(owner, never()).sendMessage(l10n.worlds.fillPreviewMissing)
    }
}
