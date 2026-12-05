package com.projectcitybuild.pcbridge.features.watchdog

import com.projectcitybuild.pcbridge.core.localconfig.Environment
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigBacking
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import com.projectcitybuild.pcbridge.core.localconfig.default
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.AlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.ChatAlerter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.OnlineStaffAlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.listeners.FlaggedConnectionJoinListener
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistration
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File
import java.util.UUID
import java.util.logging.Logger

class WatchDogModuleTest {
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"))
        whenever(it.name).thenReturn("Player")
    }
    private val result = IntegrityScanResult(
        findings = listOf(
            IntegrityFinding(
                ruleIdentifier = "item.stack_size_out_of_range",
                severity = IntegritySeverity.HIGH,
                explanation = "Invalid item property",
                location = "inventory[0]",
                itemFingerprint = "fingerprint-1",
                itemMetadata = mapOf("material" to "minecraft:stone"),
                evidence = "amount=65,max_stack_size=64",
            ),
        ),
        inspectedItems = 1,
        failedItems = 0,
        truncated = false,
        durationNanos = 0,
    )
    private val logger = Logger.getLogger("WatchDogModuleTest")

    @Test
    fun `chat reporter rejects non-e2e environments`() {
        assertThrows<IllegalStateException> {
            ChatAlerter(mock(), Environment.PRODUCTION)
        }
    }

    @Test
    fun `e2e environment sends online staff alerts and uses chat as the alert destination`() = runTest {
        whenever(player.hasPermission(WatchDogPermissions.CHAT_ALERTS.node)).thenReturn(true)
        val server = mock<Server>().also {
            whenever(it.onlinePlayers).thenReturn(setOf(player))
        }
        val outbox = mock<ReliableEventOutbox>()
        val application = application(Environment.E2E, server, outbox)

        try {
            val reporter = application.koin.get<AlertReporter>()

            assertTrue(reporter is OnlineStaffAlertReporter)
            val alert = inventoryAlert()
            reporter.alert(player, alert)

            verify(server).broadcast(
                Component.text("[E2E] ${alert.chatMessage}"),
            )
            verify(player).sendMessage(Component.text(alert.chatMessage))
            verify(outbox, never()).enqueue(any<OutboxEvent>())
        } finally {
            application.close()
        }
    }

    @Test
    fun `e2e chat reporter reports flagged connections`() = runTest {
        val server = mock<Server>()
        val reporter = ChatAlerter(server, Environment.E2E)

        reporter.alert(player, flaggedConnectionAlert())

        verify(server).broadcast(Component.text("[E2E] Flagged player connected: Player."))
    }

    @Test
    fun `production environment injects API reporter and notifies online staff`() = runTest {
        whenever(player.hasPermission(WatchDogPermissions.CHAT_ALERTS.node)).thenReturn(true)
        val server = mock<Server>().also {
            whenever(it.onlinePlayers).thenReturn(setOf(player))
        }
        val outbox = mock<ReliableEventOutbox>()
        val application = application(Environment.PRODUCTION, server, outbox)

        try {
            val reporter = application.koin.get<AlertReporter>()

            assertTrue(reporter is OnlineStaffAlertReporter)
            val alert = inventoryAlert()
            reporter.alert(player, alert)

            verify(outbox).enqueue(any<OutboxEvent>())
            verify(player).sendMessage(Component.text(alert.chatMessage))
            verify(server, never()).broadcast(any<Component>())
        } finally {
            application.close()
        }
    }

    @Test
    fun `watchdog feature registers the flagged connection join listener`() {
        val application = application(Environment.PRODUCTION, mock(), mock())

        try {
            val registration = application.koin
                .getAll<PaperFeatureRegistration>()
                .single { it.name == "watchdog" }

            assertTrue(registration.listeners.any { it.value is FlaggedConnectionJoinListener })
        } finally {
            application.close()
        }
    }

    private fun application(
        environment: Environment,
        server: Server,
        outbox: ReliableEventOutbox,
    ): KoinApplication {
        val plugin = mock<JavaPlugin>().also {
            whenever(it.server).thenReturn(server)
            whenever(it.logger).thenReturn(logger)
        }
        val localConfig = LocalConfig(
            file = File("config.json"),
            fileStorage = object : LocalConfigBacking<LocalConfigKeyValues> {
                override fun readSync(file: File) = LocalConfigKeyValues.default().copy(environment = environment)
            },
        )

        return koinApplication {
            modules(
                module {
                    single { localConfig }
                    single { plugin }
                    single { outbox }
                    single { mock<ErrorTracker>() }
                    single { mock<RemoteConfig>() }
                    single { mock<SessionStore>() }
                },
                watchDogModule,
            )
        }
    }

    private fun inventoryAlert() = WatchdogAlert(
        type = "inventory.invalid_item",
        detector = "watchdog.invalid_item",
        title = "Invalid inventory item detected",
        description = "${result.findings.size} invalid inventory finding(s) were detected.",
        chatMessage = "Invalid inventory item detected for Player: ${result.findings.size} invalid finding(s).",
        findings = result.findings,
        findingsTruncated = result.truncated,
    )

    private fun flaggedConnectionAlert() = WatchdogAlert(
        type = "player.connection_flagged",
        detector = "watchdog.connection_flagged",
        title = "Flagged player connected",
        description = "A flagged player connected to the server.",
        chatMessage = "Flagged player connected: Player.",
        connectionFlagged = true,
    )
}
