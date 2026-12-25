package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinInternalApi
import org.koin.dsl.koinApplication
import org.mockito.kotlin.mock
import kotlin.reflect.KClass

/**
 * The engine does not know the actions by name. Without these tests, an action
 * that is not bound would not run.
 */
class HotReloadActionRegistrationTest {
    /**
     * Without this, a player stays on the server after PCB banned them.
     */
    @Test
    fun `the modules of the engine bind the ban check of online players`() {
        assertEquals(setOf("BanRefreshAction"), actionsOf(PlayerDataRefreshAction::class))
    }

    @Test
    fun `the modules of the engine bind the join work that needs a session`() {
        assertEquals(
            setOf("OpElevationResumeAction", "FlaggedConnectionJoinListener", "NicknameListener"),
            actionsOf(LateAuthorizationAction::class),
        )
    }

    @OptIn(KoinInternalApi::class)
    private fun actionsOf(type: KClass<*>): Set<String?> = koinApplication {
        modules(pluginModules(plugin = mock(), openTelemetryProvider = mock()))
    }.koin.instanceRegistry.instances.values
        .map { it.beanDefinition }
        .filter { type in it.secondaryTypes }
        .map { it.primaryType.simpleName }
        .toSet()
}
