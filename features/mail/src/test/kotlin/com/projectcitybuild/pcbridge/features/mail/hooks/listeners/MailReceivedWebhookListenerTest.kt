package com.projectcitybuild.pcbridge.features.mail.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.features.mail.hooks.webhooks.PlayerMailReceived
import com.projectcitybuild.pcbridge.runtime.webhooks.events.WebhookReceivedEvent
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

class MailReceivedWebhookListenerTest {
    private val server = mock<Server>()
    private val listener = MailReceivedWebhookListener(server)
    private val recipient = onlinePlayer(canUseMail = true)
    private val recipientWithoutPermission = onlinePlayer(canUseMail = false)
    private val otherPlayer = onlinePlayer(canUseMail = true)

    init {
        listOf(recipient, recipientWithoutPermission, otherPlayer).forEach { player ->
            whenever(server.getPlayer(player.uniqueId)).thenReturn(player)
        }
    }

    @Test
    fun `tells online recipients about direct mail`() {
        listener.onMailReceived(webhook(MailCategory.direct, recipient, recipientWithoutPermission))

        verify(recipient).sendMessage(l10n.mail.newMailReceived("Notch"))
        verify(recipientWithoutPermission, never()).sendMessage(any<Component>())
        verify(otherPlayer, never()).sendMessage(any<Component>())
    }

    @Test
    fun `tells online recipients about an announcement`() {
        listener.onMailReceived(webhook(MailCategory.announcement, recipient))

        verify(recipient).sendMessage(l10n.mail.newAnnouncementReceived)
    }

    @Test
    fun `tells only the recipient about system mail`() {
        listener.onMailReceived(webhook(MailCategory.system, recipient))

        verify(recipient).sendMessage(l10n.mail.newSystemMailReceived)
        verify(otherPlayer, never()).sendMessage(any<Component>())
    }

    @Test
    fun `ignores recipients that are not online`() {
        listener.onMailReceived(
            WebhookReceivedEvent(
                PlayerMailReceived(listOf(UUID.randomUUID()), MailCategory.direct, "Notch"),
            ),
        )

        verify(recipient, never()).sendMessage(any<Component>())
    }

    private fun webhook(
        category: MailCategory,
        vararg recipients: Player,
    ) = WebhookReceivedEvent(
        PlayerMailReceived(
            playerUUIDs = recipients.map { it.uniqueId },
            category = category,
            senderName = "Notch",
        ),
    )

    private fun onlinePlayer(canUseMail: Boolean) = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.hasPermission(MailPermissions.USE.node)).thenReturn(canUseMail)
    }
}
