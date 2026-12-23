package com.projectcitybuild.pcbridge.runtime.state.store

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException

class StoreAutosaveTest {
    private val store = mock<Store>()
    private val errorTracker = mock<ErrorTracker>()

    @Test
    fun `saves changes at each interval until the timer stops`() = runTest {
        val timer = SpigotTimer(mock(), StandardTestDispatcher(testScheduler), errorTracker)
        StoreAutosave(store, timer, errorTracker).start(StartReason.SERVER_START)

        runCurrent()
        verify(store, never()).persistIfChanged()

        repeat(2) {
            advanceTimeBy(StoreAutosave.INTERVAL)
            runCurrent()
        }
        verify(store, times(2)).persistIfChanged()

        timer.shutdown()
        advanceTimeBy(StoreAutosave.INTERVAL * 2)
        verify(store, times(2)).persistIfChanged()
    }

    @Test
    fun `reports only the first of consecutive failures`() = runTest {
        val autosave = StoreAutosave(store, mock(), errorTracker)
        var fails = true
        whenever(store.persistIfChanged()).doSuspendableAnswer {
            if (fails) throw IOException("disk is full")
        }

        repeat(3) { autosave.save() }
        verify(errorTracker, times(1)).reportSafely(any())

        fails = false
        autosave.save()
        fails = true
        autosave.save()
        verify(errorTracker, times(2)).reportSafely(any())
    }
}
