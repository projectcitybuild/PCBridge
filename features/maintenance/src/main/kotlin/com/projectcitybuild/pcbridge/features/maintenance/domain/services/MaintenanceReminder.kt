package com.projectcitybuild.pcbridge.features.maintenance.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.maintenanceStateKey
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import org.bukkit.Server
import kotlin.time.Duration.Companion.minutes

/**
 * Reminds the players at an interval that the server is in maintenance.
 */
class MaintenanceReminder(
    private val store: Store,
    private val server: Server,
    private val timer: SpigotTimer,
) : BackgroundService {
    override val priority = 600

    override suspend fun start(reason: StartReason) {
        if (store.state(maintenanceStateKey).enabled) {
            enable()
        }
    }

    // The engine stops the timer.
    override suspend fun stop(reason: ShutdownReason) = Unit

    fun enable() {
        timer.scheduleRepeating(
            identifier = TIMER_ID,
            delay = INTERVAL,
            repeatingInterval = INTERVAL,
            work = { server.broadcast(l10n.maintenance.maintenanceReminder) },
        )
    }

    fun disable() = timer.cancel(TIMER_ID)

    private companion object {
        const val TIMER_ID = "maintenance:maintenance_reminder"
        val INTERVAL = 5.minutes
    }
}
