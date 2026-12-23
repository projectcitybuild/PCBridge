package com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportRequestService
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class TeleportRequestListenerTest {
    private val server = mock<Server>()
    private val requests = TeleportRequestService()
    private val listener = TeleportRequestListener(server, requests)

    @Test
    fun `a quit ends all requests of the player and tells each other player who left`() {
        val leaving = onlinePlayer()
        val target = onlinePlayer()
        val requester = onlinePlayer()
        requests.create(leaving.uniqueId, "Leaving", target.uniqueId, "Target", silent = false)
        requests.create(requester.uniqueId, "Requester", leaving.uniqueId, "Leaving", silent = false)
        val event = mock<PlayerQuitEvent>()
        whenever(event.player).thenReturn(leaving)

        listener.onPlayerQuit(event)

        verify(target).sendMessage(l10n.teleportation.teleportRequestDisconnected("Leaving"))
        verify(requester).sendMessage(l10n.teleportation.teleportRequestDisconnected("Leaving"))
        assertEquals(
            TeleportRequestService.TakeResult.Missing,
            requests.takeIncoming(target.uniqueId, requesterId = null),
        )
    }

    @Test
    fun `a request to send a player ends when the destination leaves`() {
        val staff = onlinePlayer()
        val target = onlinePlayer()
        val leaving = onlinePlayer()
        requests.createSend(
            requesterId = staff.uniqueId,
            requesterName = "Staff",
            target = TeleportRequestService.Recipient(target.uniqueId, "Target"),
            destination = TeleportRequestService.Recipient(leaving.uniqueId, "Leaving"),
            silent = false,
        )
        val event = mock<PlayerQuitEvent>()
        whenever(event.player).thenReturn(leaving)

        listener.onPlayerQuit(event)

        verify(staff).sendMessage(l10n.teleportation.teleportRequestDisconnected("Leaving"))
        verify(target).sendMessage(l10n.teleportation.teleportRequestDisconnected("Leaving"))
        assertEquals(emptyList<Any>(), requests.snapshot())
    }

    private fun onlinePlayer() = mock<Player>().also {
        val id = UUID.randomUUID()
        whenever(it.uniqueId).thenReturn(id)
        whenever(server.getPlayer(id)).thenReturn(it)
    }
}
