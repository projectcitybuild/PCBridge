package com.projectcitybuild.pcbridge.app.paperplugin.engine

import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

class EngineConnectionGuardTest {
    @Test
    fun `refuses connections while no engine is active`() {
        val event = mock<AsyncPlayerPreLoginEvent>()

        EngineConnectionGuard(isEngineActive = { false }).onPreLogin(event)

        verify(event).disallow(eq(AsyncPlayerPreLoginEvent.Result.KICK_OTHER), any<net.kyori.adventure.text.Component>())
    }

    @Test
    fun `allows connections while an engine is active`() {
        val event = mock<AsyncPlayerPreLoginEvent>()

        EngineConnectionGuard(isEngineActive = { true }).onPreLogin(event)

        verify(event, never()).disallow(any<AsyncPlayerPreLoginEvent.Result>(), any<net.kyori.adventure.text.Component>())
    }
}
