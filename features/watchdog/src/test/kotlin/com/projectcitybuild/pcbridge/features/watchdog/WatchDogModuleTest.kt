package com.projectcitybuild.pcbridge.features.watchdog

import com.projectcitybuild.pcbridge.core.localconfig.Environment
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigBacking
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import com.projectcitybuild.pcbridge.core.localconfig.default
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegrityScanResult
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.IntegritySeverity
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertChatReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertProducer
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertReporter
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
            InventoryAlertChatReporter(mock(), Environment.PRODUCTION)
        }
    }

    @Test
    fun `e2e environment injects chat reporter instead of API producer`() = runTest {
        val server = mock<Server>()
        val outbox = mock<ReliableEventOutbox>()
        val application = application(Environment.E2E, server, outbox)

        try {
            val reporter = application.koin.get<InventoryAlertReporter>()

            assertTrue(reporter is InventoryAlertChatReporter)
            reporter.report(player, result)

            verify(server).broadcast(
                Component.text("[E2E] Invalid inventory item detected for Player: 1 invalid finding(s)."),
            )
            verify(outbox, never()).enqueue(any<OutboxEvent>())
        } finally {
            application.close()
        }
    }

    @Test
    fun `production environment injects API producer without broadcasting to chat`() = runTest {
        val server = mock<Server>()
        val outbox = mock<ReliableEventOutbox>()
        val application = application(Environment.PRODUCTION, server, outbox)

        try {
            val reporter = application.koin.get<InventoryAlertReporter>()

            assertTrue(reporter is InventoryAlertProducer)
            reporter.report(player, result)

            verify(outbox).enqueue(any<OutboxEvent>())
            verify(server, never()).broadcast(any<Component>())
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
                },
                watchDogModule,
            )
        }
    }
}
