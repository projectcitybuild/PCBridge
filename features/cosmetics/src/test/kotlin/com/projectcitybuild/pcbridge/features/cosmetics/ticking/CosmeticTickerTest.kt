package com.projectcitybuild.pcbridge.features.cosmetics.ticking

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class CosmeticTickerTest {
    private class RecordingHandler(
        var failure: Exception? = null,
    ) : CosmeticTickHandler {
        val loads = mutableListOf<CosmeticLoad>()
        var stops = 0

        override fun tick(frame: CosmeticFrame) {
            loads.add(frame.load)
            failure?.let { throw it }
        }

        override fun stop() {
            stops++
        }
    }

    private val scheduler = mock<BukkitScheduler>()
    private val task = mock<BukkitTask>()
    private val server = mock<Server>().also { whenever(it.scheduler).thenReturn(scheduler) }
    private val broken = RecordingHandler(failure = IllegalStateException("Broken"))
    private val working = RecordingHandler()
    private val errorTracker = mock<ErrorTracker>()
    private val ticker = CosmeticTicker(
        server = server,
        audience = mock(),
        plugin = mock(),
        errorTracker = errorTracker,
        minecraftDispatcher = { Dispatchers.Unconfined },
        handlers = { listOf(broken, working) },
    )

    private lateinit var tick: () -> Unit

    @BeforeEach
    fun setUp() = runTest {
        whenever(scheduler.runTaskTimer(any(), any<Runnable>(), any(), any())).thenAnswer { call ->
            tick = call.getArgument<Runnable>(1)::run
            task
        }
        ticker.start(StartReason.SERVER_START)
    }

    @Test
    fun `a failure in one feature does not stop the others, and does not flood the error tracker`() {
        repeat(3) { tick() }

        assertEquals(3, working.loads.size)
        verify(errorTracker, times(1)).reportSafely(any())

        broken.failure = null
        tick()
        broken.failure = IllegalStateException("Broken again")
        tick()
        verify(errorTracker, times(2)).reportSafely(any())
    }

    @Test
    fun `nothing shows again after the stop for a hot reload`() = runTest {
        ticker.stop(ShutdownReason.ENGINE_SWAP)

        verify(task).cancel()
        assertEquals(1, working.stops)
    }

    @Test
    fun `cosmetics do less when the server is slow`() {
        listOf(39.9, 40.0, 46.9, 47.0).forEach {
            whenever(server.averageTickTime).thenReturn(it)
            tick()
        }

        assertEquals(
            listOf(CosmeticLoad.FULL, CosmeticLoad.REDUCED, CosmeticLoad.REDUCED, CosmeticLoad.PAUSED),
            working.loads,
        )
    }
}
