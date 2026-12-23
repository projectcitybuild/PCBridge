package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinInternalApi
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock

class PlayerDataRefreshActionRegistrationTest {
    /**
     * The engine does not know the actions by name. Without this test, an action
     * that is not bound would not run. A player who PCB banned during a hot
     * reload would then stay on the server.
     */
    @OptIn(KoinInternalApi::class)
    @Test
    fun `the modules of the engine bind the ban check after a hot reload`() {
        val koin = koinApplication { modules(pluginModules(plugin = mock(), openTelemetryProvider = mock())) }.koin

        val actions = koin.instanceRegistry.instances.values
            .map { it.beanDefinition }
            .filter { PlayerDataRefreshAction::class in it.secondaryTypes }
            .map { it.primaryType.simpleName }
            .toSet()

        assertEquals(setOf("BanRefreshAction"), actions)
    }
}
