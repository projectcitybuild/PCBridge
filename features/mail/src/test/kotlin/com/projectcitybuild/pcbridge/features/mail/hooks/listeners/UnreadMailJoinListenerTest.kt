package com.projectcitybuild.pcbridge.features.mail.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.UUID

class UnreadMailJoinListenerTest {
    private val repository = mock<MailRepository>()
    private val listener = UnreadMailJoinListener(repository)
    private val playerId = UUID.randomUUID()
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(playerId)
        whenever(it.isOnline).thenReturn(true)
        whenever(it.hasPermission(MailPermissions.USE.node)).thenReturn(true)
    }

    @Test
    fun `tells the player about unread mail`() = runTest {
        whenever(repository.unreadCount(playerId)).thenReturn(2)

        listener.onPlayerJoin(PlayerJoinEvent(player, Component.empty()))

        verify(player).sendMessage(l10n.mail.unreadMailOnJoin(2))
    }

    @Test
    fun `says nothing when there is no unread mail`() = runTest {
        whenever(repository.unreadCount(playerId)).thenReturn(0)

        listener.onPlayerJoin(PlayerJoinEvent(player, Component.empty()))

        verify(player, never()).sendMessage(any<Component>())
    }

    @Test
    fun `says nothing when the unread count cannot be fetched`() = runTest {
        whenever(repository.unreadCount(playerId)).thenAnswer { throw IOException("offline") }

        listener.onPlayerJoin(PlayerJoinEvent(player, Component.empty()))

        verify(player, never()).sendMessage(any<Component>())
    }

    @Test
    fun `does not check mail for players without permission`() = runTest {
        whenever(player.hasPermission(MailPermissions.USE.node)).thenReturn(false)

        listener.onPlayerJoin(PlayerJoinEvent(player, Component.empty()))

        verify(repository, never()).unreadCount(any())
    }
}
