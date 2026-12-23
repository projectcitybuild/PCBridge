package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class TeleportRequestHandoverTest {
    private val server = mock<Server>()
    private val teleportService = mock<TeleportService>()
    private val requester = UUID.randomUUID()
    private val target = UUID.randomUUID()

    private fun handover(requestService: TeleportRequestService) = TeleportRequestHandover(
        requestService = requestService,
        teleportService = teleportService,
        server = server,
        minecraftDispatcher = { Dispatchers.Unconfined },
    )

    private fun exportedRequest(): String {
        val old = TeleportRequestService()
        old.createHere(requester, "Alex", target, "Blair", silent = true)
        return handover(old).exportState()!!
    }

    @Test
    fun `no requests gives no state`() {
        assertNull(handover(TeleportRequestService()).exportState())
    }

    @Test
    fun `requests continue in the next engine and expire on time`() = runTest {
        val state = exportedRequest()
        whenever(server.getPlayer(requester)).thenReturn(mock<Player>())
        whenever(server.getPlayer(target)).thenReturn(mock<Player>())
        val next = TeleportRequestService()

        handover(next).restoreState(state)

        val restored = next.snapshot().single()
        assertEquals(requester, restored.requesterId)
        assertEquals("Blair", restored.targetName)
        assertEquals(true, restored.silent)
        assertEquals(TeleportRequest.Direction.HERE, restored.direction, "The wrong player would move")
        verify(teleportService).scheduleExpiration(restored)
    }

    @Test
    fun `a request from the console keeps its destination in the next engine`() = runTest {
        val destination = UUID.randomUUID()
        val old = TeleportRequestService()
        old.createSend(
            requesterId = TeleportRequest.CONSOLE_ID,
            requesterName = "CONSOLE",
            target = TeleportRequestService.Recipient(target, "Blair"),
            destination = TeleportRequestService.Recipient(destination, "Casey"),
            silent = false,
        )
        listOf(target, destination).forEach { whenever(server.getPlayer(it)).thenReturn(mock<Player>()) }
        val next = TeleportRequestService()

        handover(next).restoreState(handover(old).exportState()!!)

        assertEquals(old.snapshot(), next.snapshot())
    }

    @Test
    fun `requests of a player who left during the swap end, and the other player is told`() = runTest {
        val state = exportedRequest()
        val targetPlayer = mock<Player>()
        whenever(server.getPlayer(requester)).thenReturn(null)
        whenever(server.getPlayer(target)).thenReturn(targetPlayer)
        val next = TeleportRequestService()

        handover(next).restoreState(state)

        assertEquals(emptyList<Any>(), next.snapshot())
        verify(targetPlayer).sendMessage(l10n.teleportation.teleportRequestDisconnected("Alex"))
        verify(teleportService, never()).scheduleExpiration(any())
    }
}
