package com.projectcitybuild.pcbridge.app.paperplugin.engine

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import java.lang.management.GarbageCollectorMXBean

class JvmCollectionWatchTest {
    private val counts = mutableMapOf("G1 Young Generation" to 50L, "G1 Concurrent GC" to 7L, "G1 Old Generation" to 1L)
    private val collectors = counts.keys.map { collector ->
        mock<GarbageCollectorMXBean> {
            on { name } doAnswer { collector }
            on { collectionCount } doAnswer { counts.getValue(collector) }
        }
    }

    @Test
    fun `collections of the young generation do not complete the watch`() {
        val watch = JvmCollectionWatch(collectors)

        counts["G1 Young Generation"] = 500L

        assertFalse(watch.isComplete())
    }

    @Test
    fun `a concurrent cycle that started before the watch does not complete it`() {
        val watch = JvmCollectionWatch(collectors)

        counts["G1 Concurrent GC"] = 9L
        assertFalse(watch.isComplete())

        counts["G1 Concurrent GC"] = 11L
        assertTrue(watch.isComplete())
    }

    /**
     * The JVM does not define the names of the collectors. A name that changed
     * would hide all memory leaks.
     */
    @Test
    fun `a full collection of this JVM completes the watch`() {
        val watch = JvmCollectionWatch()

        System.gc()

        assertTrue(watch.isComplete())
    }
}
