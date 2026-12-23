package com.projectcitybuild.pcbridge.app.paperplugin.engine

import java.lang.management.GarbageCollectorMXBean
import java.lang.management.ManagementFactory

/**
 * Tells if the garbage collector examined all of the memory after a moment.
 */
fun interface CollectionWatch {
    fun isComplete(): Boolean
}

/**
 * Watches the garbage collector of the JVM from the moment that this class is
 * made.
 *
 * An unloaded engine is in the old generation, thus the frequent collections of
 * the young generation do not remove it. Do not start a collection to find
 * leaks: that stops the server for a moment, and an operator can disable it.
 */
class JvmCollectionWatch(
    private val collectors: List<GarbageCollectorMXBean> = ManagementFactory.getGarbageCollectorMXBeans(),
) : CollectionWatch {
    private val countsAtStart = counts()

    override fun isComplete(): Boolean = counts().any { (name, count) ->
        count - countsAtStart.getValue(name) >= NECESSARY_COLLECTIONS.getValue(name)
    }

    private fun counts(): Map<String, Long> = collectors
        .filter { it.name in NECESSARY_COLLECTIONS }
        .associate { it.name to it.collectionCount }

    private companion object {
        /**
         * The collectors that examine all of the memory, and how much their
         * count must increase. If the JVM uses a different collector, the watch
         * does not complete.
         *
         * A concurrent collector does not remove an object that was in use when
         * its cycle started. Thus wait for the cycle after the current cycle.
         * G1 counts each concurrent cycle two times.
         */
        val NECESSARY_COLLECTIONS = mapOf(
            "G1 Old Generation" to 1,
            "G1 Concurrent GC" to 4,
            "PS MarkSweep" to 1,
            "MarkSweepCompact" to 1,
            "ZGC Cycles" to 2,
            "ZGC Major Cycles" to 2,
            "Shenandoah Cycles" to 2,
        )
    }
}
