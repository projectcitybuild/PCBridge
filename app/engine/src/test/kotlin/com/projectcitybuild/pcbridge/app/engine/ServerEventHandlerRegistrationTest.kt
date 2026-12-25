package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinInternalApi
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock

class ServerEventHandlerRegistrationTest {
    /**
     * The engine ignores an event that has no handler. This test also fails if
     * the specification of PCB has a new type.
     */
    @OptIn(KoinInternalApi::class)
    @Test
    fun `the modules of the engine bind one handler for each type of event`() {
        val koin = koinApplication { modules(pluginModules(plugin = mock(), openTelemetryProvider = mock())) }.koin

        val handlers = koin.instanceRegistry.instances.values
            .map { it.beanDefinition }
            .filter { ServerEventHandler::class in it.secondaryTypes }
            .map { it.primaryType.simpleName }
            .toSet()

        assertEquals(
            setOf(
                "ConfigChangedHandler",
                "CosmeticsChangedHandler",
                "MailReceivedHandler",
                "PlayerChangedHandler",
            ),
            handlers,
        )
        assertEquals(ServerEventType.entries.size, handlers.size)
    }
}
