package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinInternalApi
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock

class MissedJoinActionRegistrationTest {
    /**
     * The engine does not know the actions by name. Without this test, an action
     * that is not bound would not run. A flagged player, or a player with an
     * invalid item, could then join in a hot reload without an alert.
     */
    @OptIn(KoinInternalApi::class)
    @Test
    fun `the modules of the engine bind the work for joins in a hot reload`() {
        val koin = koinApplication { modules(pluginModules(plugin = mock(), openTelemetryProvider = mock())) }.koin

        val actions = koin.instanceRegistry.instances.values
            .map { it.beanDefinition }
            .filter { MissedJoinAction::class in it.secondaryTypes }
            .map { it.primaryType.simpleName }
            .toSet()

        assertEquals(
            setOf(
                "FlaggedConnectionJoinListener",
                "InventoryScanJoinListener",
                "UnreadMailJoinListener",
                "PlayerSpeedJoinListener",
            ),
            actions,
        )
    }
}
