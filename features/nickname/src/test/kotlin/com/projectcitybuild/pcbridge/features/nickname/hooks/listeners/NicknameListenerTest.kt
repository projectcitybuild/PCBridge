package com.projectcitybuild.pcbridge.features.nickname.hooks.listeners

import com.projectcitybuild.pcbridge.features.nickname.domain.repositories.NicknameRepository
import com.projectcitybuild.pcbridge.features.nickname.domain.services.NicknameDisplay
import kotlinx.coroutines.runBlocking
import org.bukkit.entity.Player
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class NicknameListenerTest {
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
    }
    private val nicknames = mock<NicknameRepository>()
    private val display = mock<NicknameDisplay>()
    private val listener = NicknameListener(mock(), nicknames, display)

    @Test
    fun `shows the saved nickname`() = runBlocking<Unit> {
        whenever(nicknames.cached(player.uniqueId)).thenReturn("Builder")

        listener.onLateAuthorization(player)

        verify(display).apply(player, "Builder")
    }

    @Test
    fun `keeps the display name of a player without a saved nickname`() = runBlocking<Unit> {
        listener.onLateAuthorization(player)

        verify(display, never()).apply(any(), anyOrNull())
    }
}
