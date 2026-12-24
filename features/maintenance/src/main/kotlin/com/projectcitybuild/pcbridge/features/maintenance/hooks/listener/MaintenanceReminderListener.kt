package com.projectcitybuild.pcbridge.features.maintenance.hooks.listener

import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceToggledEvent
import com.projectcitybuild.pcbridge.features.maintenance.domain.services.MaintenanceReminder
import com.projectcitybuild.pcbridge.features.maintenance.maintenanceTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.tracedSync
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class MaintenanceReminderListener(
    private val reminder: MaintenanceReminder,
) : Listener {
    @EventHandler
    fun onMaintenanceToggled(event: MaintenanceToggledEvent) = event.tracedSync(maintenanceTracer, this::class.java) {
        if (event.enabled) {
            reminder.enable()
        } else {
            reminder.disable()
        }
    }
}
