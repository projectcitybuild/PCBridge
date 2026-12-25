package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinInternalApi
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock

class BackgroundServiceRegistrationTest {
    /**
     * The engine does not know the services by name. Without this test, a
     * service that is not bound would not start, and there would be no error.
     */
    @OptIn(KoinInternalApi::class)
    @Test
    fun `the modules of the engine bind each background service`() {
        val koin = koinApplication { modules(pluginModules(plugin = mock(), openTelemetryProvider = mock())) }.koin

        val services = koin.instanceRegistry.instances.values
            .map { it.beanDefinition }
            .filter { BackgroundService::class in it.secondaryTypes }
            .map { it.primaryType.simpleName }
            .toSet()

        assertEquals(
            setOf(
                "AfkIdleChecker",
                "AnnouncementBackgroundService",
                "CosmeticCatalogueLoader",
                "CosmeticEntities",
                "CosmeticTicker",
                "DiscordBridgeLifecycle",
                "MaintenanceReminder",
                "MissedWebhookRecovery",
                "OnlinePlayersReporter",
                "PlayerPingUpdater",
                "StatsBackgroundService",
                "StoreAutosave",
                "VoteBackgroundService",
            ),
            services,
        )
    }
}
