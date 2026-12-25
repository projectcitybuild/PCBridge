package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.platform.paper.teleportation.TeleportRecorder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinInternalApi
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock

/**
 * The teleporter does not know the recorders by name. Without this test, a
 * recorder that is not bound would not run. Then a player cannot go back, or
 * PCB does not get the teleport.
 */
class TeleportRecorderRegistrationTest {
    @OptIn(KoinInternalApi::class)
    @Test
    fun `the modules of the engine bind the recorders of teleports`() {
        val recorders = koinApplication {
            modules(pluginModules(plugin = mock(), openTelemetryProvider = mock()))
        }.koin.instanceRegistry.instances.values
            .map { it.beanDefinition }
            .filter { TeleportRecorder::class in it.secondaryTypes }
            .map { it.primaryType.simpleName }
            .toSet()

        assertEquals(setOf("TeleportHistoryStorage", "TeleportHistoryOutbox"), recorders)
    }
}
