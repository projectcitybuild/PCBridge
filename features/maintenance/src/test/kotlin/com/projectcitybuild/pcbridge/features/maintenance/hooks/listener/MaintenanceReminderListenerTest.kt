package com.projectcitybuild.pcbridge.features.maintenance.hooks.listener

import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceState
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceToggledEvent
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.maintenanceStateKey
import com.projectcitybuild.pcbridge.features.maintenance.domain.services.MaintenanceReminder
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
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
    private val timer = SpigotTimer(mock<JavaPlugin>(), StandardTestDispatcher(scheduler), mock())
    private val store = mock<Store>()
    private val reminder = MaintenanceReminder(store, server, timer)
    private val listener = MaintenanceReminderListener(reminder)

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
    fun `continues the reminders after a hot reload during maintenance`() = runTest {
        whenever(store.state(maintenanceStateKey)).thenReturn(MaintenanceState(enabled = true))

        reminder.start(StartReason.ENGINE_SWAP)
        assertTrue(remindersInNextHour() > 1)

        listener.onMaintenanceToggled(MaintenanceToggledEvent(false))
        assertEquals(0, remindersInNextHour())
    }

    @Test
    fun `sends no reminders when an engine starts without maintenance`() = runTest {
        whenever(store.state(maintenanceStateKey)).thenReturn(MaintenanceState(enabled = false))

        reminder.start(StartReason.SERVER_START)
        assertEquals(0, remindersInNextHour())
    }

    private fun remindersInNextHour(): Int {
        val before = reminderCount
        scheduler.advanceTimeBy(1.hours.inWholeMilliseconds)
        scheduler.runCurrent()
        return reminderCount - before
    }
}
