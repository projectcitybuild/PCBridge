package com.projectcitybuild.pcbridge.features.worlds.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.worlds.domain.data.WorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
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
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.time.Duration.Companion.seconds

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

    private fun running(checked: Long) = FillHandover.Running(
        worldId = worldId,
        ownerId = ownerId,
        chunkCountUpperBound = border.geometry.chunkCountUpperBound(),
        checked = checked,
        generated = 1,
    )

    @Test
    fun `a fill that continues skips the chunks that it checked before`() = runTest {
        whenever(world.getChunkAtAsync(any<Int>(), any<Int>(), eq(false)))
            .thenReturn(CompletableFuture.completedFuture(mock<Chunk>()))

        val resumed = service.resume(running(checked = 2))

        assertTrue(resumed)
        verify(world, times((chunkCount - 2).toInt())).getChunkAtAsync(any<Int>(), any<Int>(), eq(false))
        verify(owner).sendMessage(l10n.worlds.fillResumed(2, border.geometry.chunkCountUpperBound(), 1))
        verify(owner).sendMessage(l10n.worlds.fillComplete(chunkCount, border.geometry.chunkCountUpperBound(), 1))
        verify(owner, never()).sendMessage(l10n.worlds.fillStarted)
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
        whenever(owner.uniqueId).thenReturn(ownerId)
        whenever(owner.world).thenReturn(world)
        whenever(owner.isOnline).thenReturn(true)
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
