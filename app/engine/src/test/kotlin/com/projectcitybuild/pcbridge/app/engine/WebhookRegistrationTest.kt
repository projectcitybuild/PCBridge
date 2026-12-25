package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock

class WebhookRegistrationTest {
    /**
     * PCB sends requests to these paths. If a route is not bound, PCB gets a
     * 404 and there is no error on the server.
     */
    @Test
    fun `the modules of the engine bind each webhook`() {
        val koin = koinApplication { modules(pluginModules(plugin = mock(), openTelemetryProvider = mock())) }.koin

        assertEquals(
            listOf(
                "events/ban/ip",
                "events/ban/uuid",
                "events/config",
                "events/cosmetics/sync",
                "events/mail/received",
                "events/player/sync",
                "events/warps/sync",
            ),
            koin.getAll<WebhookRoute>().map { it.path }.sorted(),
        )
    }
}
