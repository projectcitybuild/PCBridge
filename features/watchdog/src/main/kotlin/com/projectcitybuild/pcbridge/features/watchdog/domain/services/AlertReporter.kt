package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import org.bukkit.entity.Player
import java.util.UUID

interface AlertReporter {
    suspend fun alert(
        player: Player,
        alert: WatchdogAlert,
    ): UUID?
}
