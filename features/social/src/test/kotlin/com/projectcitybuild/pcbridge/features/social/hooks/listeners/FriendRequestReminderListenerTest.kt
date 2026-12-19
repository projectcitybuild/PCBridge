package com.projectcitybuild.pcbridge.features.social.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.time.LocalDateTime
import java.util.UUID

class FriendRequestReminderListenerTest {
    private val uuid = UUID.randomUUID()

    private fun player(hasPermission: Boolean = true) = mock<Player> {
        on { uniqueId } doReturn uuid
        on { name } doReturn "Notch"
        on { hasPermission(any<String>()) } doReturn hasPermission
    }

    private suspend fun join(
        player: Player,
        incomingFriendRequests: Int,
    ) {
        val session = SessionStore()
        session.mutate { state ->
            state.copy(
                players = mapOf(
                    uuid to PlayerSession(
                        PlayerSyncedState.Valid(incomingFriendRequests = incomingFriendRequests),
                        LocalDateTime.now(),
                    ),
                ),
            )
        }
        FriendRequestReminderListener(session).onPlayerJoin(PlayerJoinEvent(player, Component.empty()))
    }

    @Test
    fun `reminds the player of pending friend requests`() = runTest {
        val player = player()

        join(player, incomingFriendRequests = 2)

        verify(player).sendMessage(l10n.social.pendingFriendRequestsReminder(2))
    }

    @Test
    fun `says nothing when there are no pending requests`() = runTest {
        val player = player()

        join(player, incomingFriendRequests = 0)

        verify(player, never()).sendMessage(any<Component>())
    }

    @Test
    fun `says nothing to players without the social permission`() = runTest {
        val player = player(hasPermission = false)

        join(player, incomingFriendRequests = 3)

        verify(player, never()).sendMessage(any<Component>())
    }
}
