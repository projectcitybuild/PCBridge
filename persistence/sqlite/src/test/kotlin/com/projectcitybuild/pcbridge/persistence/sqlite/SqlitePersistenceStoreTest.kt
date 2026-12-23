package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.seconds

class SqlitePersistenceStoreTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `caller that cannot continue does not block the database`() = runBlocking {
        SqlitePersistenceStore(tempDir.resolve("test.db")).use { store ->
            val stoppedServerThread = StoppedServerThread()
            // If the block ends before the caller suspends, the caller continues
            // without the dispatcher, and there is no continuation to drop.
            val callerSuspended = CountDownLatch(1)
            val caller = launch(stoppedServerThread, CoroutineStart.UNDISPATCHED) {
                store.withConnection { callerSuspended.await() }
            }
            callerSuspended.countDown()
            try {
                withTimeout(5.seconds) { stoppedServerThread.continuationDropped.await() }

                val result = withTimeout(5.seconds) { store.withConnection { "available" } }

                assertEquals("available", result)
            } finally {
                stoppedServerThread.release(caller)
            }
        }
    }

    /**
     * Drops continuations, as the MCCoroutine dispatcher does when the plugin is
     * disabled.
     */
    private class StoppedServerThread : CoroutineDispatcher() {
        val continuationDropped = CompletableDeferred<Unit>()

        @Volatile
        private var dropped: Runnable? = null

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            dropped = block
            continuationDropped.complete(Unit)
        }

        /** Lets [caller] complete, so that the test can end. */
        fun release(caller: Job) {
            caller.cancel()
            dropped?.run()
        }
    }
}
