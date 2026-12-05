package com.projectcitybuild.pcbridge.features.watchdog.listeners

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.AlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import com.projectcitybuild.pcbridge.features.watchdog.watchDogTracer
import io.opentelemetry.api.trace.Span
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.java.JavaPlugin
import java.util.logging.Level
import kotlin.time.Duration.Companion.milliseconds

class InventoryScanJoinListener(
    private val scanner: InventoryIntegrityScanner,
    private val alertReporter: AlertReporter,
    private val plugin: JavaPlugin,
    private val errorTracker: ErrorTracker,
) : Listener {
    @EventHandler
    suspend fun onPlayerJoin(event: PlayerJoinEvent) {
        // Let the join event and other listeners finish before reading
        // the player's inventory.
        delay(50.milliseconds)

        if (!event.player.isOnline) return

        try {
            val result = watchDogTracer.trace("inventory.scan") {
                val scanResult = withContext(plugin.minecraftDispatcher) {
                    scanner.scan(event.player)
                }
                Span.current().apply {
                    setAttribute("inventory.scan.inspected_items", scanResult.inspectedItems.toLong())
                    setAttribute("inventory.scan.failed_items", scanResult.failedItems.toLong())
                    setAttribute("inventory.scan.findings", scanResult.findings.size.toLong())
                    setAttribute("inventory.scan.truncated", scanResult.truncated)
                    setAttribute("inventory.scan.duration_nanos", scanResult.durationNanos)
                }
                scanResult
            }
            if (result.findings.isNotEmpty()) {
                alertReporter.alert(
                    event.player,
                    WatchdogAlert(
                        type = "inventory.invalid_item",
                        detector = "watchdog.invalid_item",
                        title = "Invalid inventory item detected",
                        description = "${result.findings.size} invalid inventory finding(s) were detected.",
                        chatMessage = "Invalid inventory item detected for ${event.player.name}: " +
                            "${result.findings.size.coerceAtMost(20)} invalid finding(s).",
                        findings = result.findings,
                        findingsTruncated = result.truncated,
                    ),
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            plugin.logger.log(Level.SEVERE, "Failed to scan inventory after player join", failure)
            errorTracker.reportSafely(failure)
        }
    }
}
