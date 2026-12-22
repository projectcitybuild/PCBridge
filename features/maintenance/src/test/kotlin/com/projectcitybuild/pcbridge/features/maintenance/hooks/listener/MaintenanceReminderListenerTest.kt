package com.projectcitybuild.pcbridge.features.maintenance.hooks.listener

import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceState
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceToggledEvent
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.maintenanceStateKey
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.event.server.PluginEnableEvent
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
class MaintenanceReminderListenerTest {
    private var reminderCount = 0
    private val server = mock<Server> {
        on { broadcast(any<Component>()) } doAnswer {
            reminderCount++
            1
        }
    }
    private val scheduler = TestCoroutineScheduler()
    private val plugin = mock<JavaPlugin>()
    private val timer = SpigotTimer(plugin, StandardTestDispatcher(scheduler), mock())
    private val store = mock<Store>()
    private val listener = MaintenanceReminderListener(plugin, store, server, timer)

    @AfterEach
    fun tearDown() = timer.shutdown()

    @Test
    fun `reminds players while maintenance is on and stops when it is turned off`() {
        listener.onMaintenanceToggled(MaintenanceToggledEvent(true))
        assertTrue(remindersInNextHour() > 1)

        listener.onMaintenanceToggled(MaintenanceToggledEvent(false))
        assertEquals(0, remindersInNextHour())
    }

    @Test
    fun `resumes reminders when the server restarts during maintenance`() {
        whenever(store.state(maintenanceStateKey)).thenReturn(MaintenanceState(enabled = true))

        listener.onPluginEnable(enableEvent(plugin))
        assertTrue(remindersInNextHour() > 1)

        listener.onPluginDisable(disableEvent(plugin))
        assertEquals(0, remindersInNextHour())
    }

    @Test
    fun `other plugins do not start or stop reminders`() {
        whenever(store.state(maintenanceStateKey)).thenReturn(MaintenanceState(enabled = true))

        listener.onPluginEnable(enableEvent(mock<JavaPlugin>()))
        assertEquals(0, remindersInNextHour())

        listener.onPluginEnable(enableEvent(plugin))
        listener.onPluginDisable(disableEvent(mock<JavaPlugin>()))
        assertTrue(remindersInNextHour() > 1)
    }

    private fun remindersInNextHour(): Int {
        val before = reminderCount
        scheduler.advanceTimeBy(1.hours.inWholeMilliseconds)
        scheduler.runCurrent()
        return reminderCount - before
    }

    private fun enableEvent(plugin: Plugin) = mock<PluginEnableEvent>().also { whenever(it.plugin).thenReturn(plugin) }

    private fun disableEvent(plugin: Plugin) = mock<PluginDisableEvent>().also { whenever(it.plugin).thenReturn(plugin) }
}
