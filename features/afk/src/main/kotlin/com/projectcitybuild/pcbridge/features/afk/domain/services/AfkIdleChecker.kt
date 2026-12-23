package com.projectcitybuild.pcbridge.features.afk.domain.services

import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.scheduling.PeriodicRunner
import kotlin.time.Duration.Companion.seconds

/**
 * Marks the players who do nothing as AFK.
 */
class AfkIdleChecker(
    private val afkService: AfkService,
    private val localConfig: LocalConfig,
) : BackgroundService {
    override val priority = 600

    private val runner = PeriodicRunner(10.seconds)

    override suspend fun start(reason: StartReason) {
        if (localConfig.get().afkEnabled) {
            runner.start { afkService.markIdlePlayers() }
        }
    }

    override suspend fun stop(reason: ShutdownReason) = runner.shutdown()
}
