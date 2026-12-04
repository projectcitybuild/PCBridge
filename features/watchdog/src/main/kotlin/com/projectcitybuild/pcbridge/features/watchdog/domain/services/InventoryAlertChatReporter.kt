package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.core.localconfig.Environment
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID

class InventoryAlertChatReporter(
    private val server: Server,
    environment: Environment,
) : InventoryAlertReporter {
    init {
        check(environment.isE2e) {
            "Inventory chat alerts are only available in the E2E environment"
        }
    }

    override suspend fun report(
        player: Player,
        result: IntegrityScanResult,
    ): UUID? {
        val findingCount = result.findings.size.coerceAtMost(MAX_EVIDENCE_FINDINGS)
        if (findingCount == 0) return null

        server.broadcast(
            Component.text(
                "[E2E] Invalid inventory item detected for ${player.name}: " +
                    "$findingCount invalid finding(s).",
            ),
        )
        return null
    }

    private companion object {
        const val MAX_EVIDENCE_FINDINGS = 20
    }
}
