package com.projectcitybuild.pcbridge.platform.paper.scheduling

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.bukkit.plugin.IllegalPluginAccessException
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.seconds

class EnabledPluginDispatcherTest {
    private val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "bukkit-async") }
    private val bukkitAsync = BukkitSchedulerLikeDispatcher(executor.asCoroutineDispatcher())
    private val plugin = mock<Plugin>()

    @AfterEach
    fun tearDown() {
        executor.shutdownNow()
    }

    @Test
    fun `uses the delegate while the plugin is enabled`() {
        bukkitAsync.enabled = true
        whenever(plugin.isEnabled).thenReturn(true)
        val dispatcher = EnabledPluginDispatcher(plugin, bukkitAsync)

        assertEquals("bukkit-async", threadNameOf(dispatcher))
    }

    @Test
    fun `uses the fallback when the plugin is disabled`() {
        whenever(plugin.isEnabled).thenReturn(false)
        val dispatcher = EnabledPluginDispatcher(plugin, bukkitAsync)

        assertFalse(threadNameOf(dispatcher) == "bukkit-async")
        assertEquals(0, bukkitAsync.refused)
    }

    @Test
    fun `uses the fallback when the delegate refuses because the plugin became disabled`() {
        // isEnabled is still true when the dispatcher checks it.
        whenever(plugin.isEnabled).thenReturn(true)
        val dispatcher = EnabledPluginDispatcher(plugin, bukkitAsync)

        assertFalse(threadNameOf(dispatcher) == "bukkit-async")
        assertEquals(1, bukkitAsync.refused)
    }

    @Test
    fun `cancelled timer jobs complete when the plugin is disabled before shutdown`() = runBlocking {
        bukkitAsync.enabled = true
        whenever(plugin.isEnabled).thenReturn(true)
        val timer = SpigotTimer(
            plugin = mock(),
            context = EnabledPluginDispatcher(plugin, bukkitAsync),
            errorTracker = mock(),
        )
        val started = CountDownLatch(2)
        timer.scheduleRepeating("repeating", repeatingInterval = 60.seconds) { started.countDown() }
        timer.scheduleOnce("once", delay = 60.seconds) {}
        timer.scheduleOnce("marker", delay = 0.seconds) { started.countDown() }
        assertTrue(started.await(5, TimeUnit.SECONDS))

        // Paper disables the plugin, then calls onDisable.
        bukkitAsync.enabled = false
        whenever(plugin.isEnabled).thenReturn(false)

        // The timer continues after its own timeout. Thus that timeout must be longer.
        withTimeout(5.seconds) { timer.shutdownAndJoin(timeout = 60.seconds) }

        assertTrue(timer.isClosed)
    }

    private fun threadNameOf(dispatcher: CoroutineDispatcher): String {
        var name = ""
        val done = CountDownLatch(1)
        dispatcher.dispatch(
            EmptyCoroutineContext,
            Runnable {
                name = Thread.currentThread().name
                done.countDown()
            },
        )
        assertTrue(done.await(5, TimeUnit.SECONDS))
        return name
    }

    /**
     * Acts as the Bukkit scheduler: it refuses tasks when the plugin is
     * disabled.
     */
    private class BukkitSchedulerLikeDispatcher(
        private val executor: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        @Volatile var enabled = false

        @Volatile var refused = 0

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            if (!enabled) {
                refused++
                throw IllegalPluginAccessException("Plugin attempted to register task while disabled")
            }
            executor.dispatch(context, block)
        }
    }
}
