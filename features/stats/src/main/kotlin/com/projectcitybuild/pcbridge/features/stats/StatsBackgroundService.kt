package com.projectcitybuild.pcbridge.features.stats

import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason

class StatsBackgroundService(
    private val statsCollector: StatsCollector,
) : BackgroundService {
    override val priority = 200

    override suspend fun start(reason: StartReason) = statsCollector.start()

    override suspend fun stop(reason: ShutdownReason) = statsCollector.shutdown()

    // The listeners can record statistics after the collector stops.
    override suspend fun onListenersStopped() = statsCollector.flush()
}
