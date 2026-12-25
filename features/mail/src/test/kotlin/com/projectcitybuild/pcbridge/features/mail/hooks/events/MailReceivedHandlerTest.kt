package com.projectcitybuild.pcbridge.features.mail.hooks.events

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerMailEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class MailReceivedHandlerTest {
    private val server = mock<Server>()
    private val handler = MailReceivedHandler(server)
    private val recipient = onlinePlayer(canUseMail = true)
    private val recipientWithoutPermission = onlinePlayer(canUseMail = false)
    private val otherPlayer = onlinePlayer(canUseMail = true)

    @Test
    fun `tells online recipients about direct mail`() = runTest {
        val offlineRecipient = mock<Player>().also { whenever(it.uniqueId).thenReturn(UUID.randomUUID()) }

        handler.handle(event(MailCategory.direct, offlineRecipient, recipient, recipientWithoutPermission))

        verify(recipient).sendMessage(l10n.mail.newMailReceived("Notch"))
        verify(recipientWithoutPermission, never()).sendMessage(any<Component>())
        verify(otherPlayer, never()).sendMessage(any<Component>())
    }

    @Test
    fun `tells online recipients about an announcement`() = runTest {
        handler.handle(event(MailCategory.announcement, recipient))

        verify(recipient).sendMessage(l10n.mail.newAnnouncementReceived)
    }

    @Test
    fun `tells online recipients about system mail`() = runTest {
        handler.handle(event(MailCategory.system, recipient))

        verify(recipient).sendMessage(l10n.mail.newSystemMailReceived)
    }

    private fun event(
        category: MailCategory,
        vararg recipients: Player,
    ) = MinecraftServerEventData(
        id = 1,
        type = ServerEventType.mail_received,
        mail = MinecraftServerMailEventData(
            // PCB sends UUIDs without hyphens
            playerUuids = recipients.map { it.uniqueId.toString().replace("-", "") },
            category = category,
            sender = "Notch",
        ),
    )

    private fun onlinePlayer(canUseMail: Boolean): Player {
        val uuid = UUID.randomUUID()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.hasPermission(MailPermissions.USE.node)).thenReturn(canUseMail)
        whenever(server.getPlayer(uuid)).thenReturn(player)
        return player
    }
}
