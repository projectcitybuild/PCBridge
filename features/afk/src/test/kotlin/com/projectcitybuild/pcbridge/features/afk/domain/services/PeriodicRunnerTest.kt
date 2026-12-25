package com.projectcitybuild.pcbridge.features.afk.domain.services

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The runner uses its own dispatcher. Thus these tests wait for signals from the
 * action. The timeouts only stop a broken runner from blocking the build.
 */
class PeriodicRunnerTest {
    private val runner = PeriodicRunner(1.milliseconds)

    @AfterEach
    fun tearDown() = runBlocking { runner.shutdown() }

    @Test
    fun `runs the action repeatedly until it is stopped`() = runTestWithTimeout {
        val runCount = AtomicInteger()
        val thirdRun = CompletableDeferred<Unit>()

        runner.start {
            if (runCount.incrementAndGet() == 3) thirdRun.complete(Unit)
        }
        thirdRun.await()
        assertTrue(runner.running)

        // This never returns if the loop ignores cancellation
        runner.stopAndJoin()
        assertFalse(runner.running)
    }

    @Test
    fun `keeps running after the action fails`() = runTestWithTimeout {
        val runCount = AtomicInteger()
        val ranAfterFailure = CompletableDeferred<Unit>()

        runner.start {
            if (runCount.incrementAndGet() == 1) throw IOException("temporary failure")
            ranAfterFailure.complete(Unit)
        }

        ranAfterFailure.await()
    }

    @Test
    fun `starting again replaces the previous action`() = runTestWithTimeout {
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()

        runner.start {
            firstStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                firstCancelled.complete(Unit)
            }
        }
        firstStarted.await()
        runner.start { secondStarted.complete(Unit) }

        firstCancelled.await()
        secondStarted.await()
        assertTrue(runner.running)
    }

    @Test
    fun `an action can stop its own runner and start it again later`() = runTestWithTimeout {
        // With this interval, only a restart can cause a second run
        val runner = PeriodicRunner(1.hours)
        val restarted = CompletableDeferred<Unit>()

        val firstRun = CompletableDeferred<Unit>()
        runner.start {
            runner.stop()
            firstRun.complete(Unit)
        }
        firstRun.await()
        assertFalse(runner.running)

        runner.start { restarted.complete(Unit) }
        restarted.await()
        runner.shutdown()
    }

    @Test
    fun `rejects new work after shutdown`() = runTestWithTimeout {
        runner.start { }
        runner.shutdown()

        assertFalse(runner.running)
        assertThrows<IllegalStateException> { runner.start { } }
    }

    private fun runTestWithTimeout(block: suspend () -> Unit) = runBlocking {
        withTimeout(10.seconds) { block() }
    }
}
