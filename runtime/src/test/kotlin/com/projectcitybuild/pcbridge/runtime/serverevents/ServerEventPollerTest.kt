package com.projectcitybuild.pcbridge.runtime.serverevents

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerMailEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerEventHttpService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import java.io.IOException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ServerEventPollerTest {
    private val errorTracker = mock<ErrorTracker>()

    /** As in PCB, events stay here until the server acknowledges them. */
    private val pending = mutableListOf<MinecraftServerEventData>()
    private val pollTimes = mutableListOf<Long>()
    private var isPcbAvailable = true

    private val handled = mutableListOf<Int>()
    private var handle: suspend (MinecraftServerEventData) -> Unit = {}

    /**
     * Runs the poller in virtual time, and stops it at the end of the test.
     */
    private fun test(body: suspend TestScope.(ServerEventPoller) -> Unit) = runTest {
        val httpService = mock<ServerEventHttpService>()
        httpService.stub {
            onBlocking { poll(any()) } doSuspendableAnswer { call ->
                pollTimes += currentTime
                if (!isPcbAvailable) throw IOException("offline")
                val acknowledged = call.getArgument<List<Int>>(0)
                pending.removeAll { it.id in acknowledged }
                pending.toList()
            }
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val poller = ServerEventPoller(
            httpService = httpService,
            handlers = { listOf(handlerOf(ServerEventType.player_changed), handlerOf(ServerEventType.mail_received)) },
            errorTracker = errorTracker,
            minecraftDispatcher = { dispatcher },
            dispatcher = dispatcher,
        )
        try {
            body(poller)
        } finally {
            poller.stop(ShutdownReason.SERVER_STOP)
        }
    }

    private fun handlerOf(handledType: ServerEventType) = object : ServerEventHandler {
        override val type = handledType

        override suspend fun handle(event: MinecraftServerEventData) {
            handled += event.id
            handle.invoke(event)
        }
    }

    private fun playerChanged(
        id: Int,
        player: String = "player$id",
    ) = MinecraftServerEventData(id = id, type = ServerEventType.player_changed, key = player)

    private fun mailReceived(id: Int) = MinecraftServerEventData(
        id = id,
        type = ServerEventType.mail_received,
        mail = MinecraftServerMailEventData(playerUuids = emptyList(), category = MailCategory.direct, sender = "Notch"),
    )

    @Test
    fun `handles an event once, and acknowledges it immediately`() = test { poller ->
        pending += playerChanged(1)

        poller.start(StartReason.SERVER_START)
        runCurrent()

        assertEquals(listOf(1), handled)
        assertEquals(emptyList<Any>(), pending)
        advanceTimeBy(1.minutes)
        assertEquals(listOf(1), handled)
    }

    @Test
    fun `asks for events at the interval while there are none`() = test { poller ->
        poller.start(StartReason.SERVER_START)
        advanceTimeBy(16.seconds)

        assertEquals(listOf(0L, 5_000L, 10_000L, 15_000L), pollTimes)
    }

    @Test
    fun `handles repeats of a change once, but tells about each mail`() = test { poller ->
        pending += listOf(playerChanged(1, "Steve"), playerChanged(2, "Alex"), playerChanged(3, "Steve"), mailReceived(4), mailReceived(5))

        poller.start(StartReason.SERVER_START)
        runCurrent()

        assertEquals(listOf(2, 3, 4, 5), handled.sorted())
        assertEquals(emptyList<Any>(), pending)
    }

    @Test
    fun `an event that fails is tried again at the interval, and does not prevent other events`() = test { poller ->
        pending += listOf(playerChanged(1), playerChanged(2))
        var failures = 0
        handle = { if (it.id == 1 && ++failures <= 2) throw IOException("offline") }

        poller.start(StartReason.SERVER_START)
        advanceTimeBy(4.seconds)
        assertEquals(listOf(1, 2), handled)

        advanceTimeBy(7.seconds)
        assertEquals(listOf(1, 2, 1, 1), handled)
        assertEquals(emptyList<Any>(), pending)
        verify(errorTracker, never()).reportSafely(any())
    }

    @Test
    fun `an event that always fails is reported once and removed`() = test { poller ->
        pending += playerChanged(1)
        handle = { throw IllegalStateException("bug") }

        poller.start(StartReason.SERVER_START)
        advanceTimeBy(1.hours)

        assertEquals(ServerEventPoller.MAX_ATTEMPTS, handled.size)
        assertEquals(emptyList<Any>(), pending)
        verify(errorTracker).reportSafely(any<IllegalStateException>())
    }

    @Test
    fun `removes an event of an unknown type or without a handler`() = test { poller ->
        pending += listOf(
            MinecraftServerEventData(id = 1, type = null),
            MinecraftServerEventData(id = 2, type = ServerEventType.config_changed),
        )

        poller.start(StartReason.SERVER_START)
        runCurrent()

        assertEquals(emptyList<Any>(), pending)
        verify(errorTracker, never()).reportSafely(any())
    }

    @Test
    fun `asks less frequently during an outage, and then continues`() = test { poller ->
        isPcbAvailable = false
        poller.start(StartReason.SERVER_START)
        advanceTimeBy(1.hours)

        val delays = pollTimes.zipWithNext { first, second -> second - first }
        assertTrue(delays.all { it <= 60_000 }, "$delays")
        assertTrue(delays.drop(5).all { it >= 30_000 }, "$delays")

        isPcbAvailable = true
        pending += playerChanged(1)
        advanceTimeBy(61.seconds)
        assertEquals(listOf(1), handled)
        pollTimes.clear()
        advanceTimeBy(20.seconds)
        assertTrue(pollTimes.size >= 3, "$pollTimes")
    }

    @Test
    fun `an acknowledgement that PCB did not receive is sent again, and the event is not repeated`() = test { poller ->
        pending += playerChanged(1)
        handle = { isPcbAvailable = false }
        poller.start(StartReason.SERVER_START)
        advanceTimeBy(2.minutes)
        assertEquals(1, pending.size)

        isPcbAvailable = true
        advanceTimeBy(61.seconds)

        assertEquals(emptyList<Any>(), pending)
        assertEquals(listOf(1), handled)
    }

    @Test
    fun `an event that a stop interrupts stays for the next engine`() = test { poller ->
        pending += playerChanged(1)
        handle = { awaitCancellation() }
        poller.start(StartReason.SERVER_START)
        runCurrent()

        poller.stop(ShutdownReason.ENGINE_SWAP)
        advanceTimeBy(1.minutes)

        assertEquals(1, pending.size)
        assertEquals(1, pollTimes.size)
    }
}
