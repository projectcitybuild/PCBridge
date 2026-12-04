package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import org.bukkit.entity.Player
import java.util.UUID

interface InventoryAlertReporter {
    suspend fun report(
        player: Player,
        result: IntegrityScanResult,
    ): UUID?
}
