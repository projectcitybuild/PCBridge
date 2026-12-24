package com.projectcitybuild.pcbridge.features.mail.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.features.mail.hooks.webhooks.PlayerMailReceived
import com.projectcitybuild.pcbridge.features.mail.mailTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.tracedSync
import com.projectcitybuild.pcbridge.runtime.webhooks.events.WebhookReceivedEvent
import org.bukkit.Server
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

/**
 * Tells online players straight away when PCB says that they received mail.
 * Players that are offline are told when they next join.
 */
class MailReceivedWebhookListener(
    private val server: Server,
) : Listener {
    @EventHandler
    fun onMailReceived(event: WebhookReceivedEvent) = event.tracedSync(mailTracer, this::class.java) {
        val webhook = event.webhook
        if (webhook !is PlayerMailReceived) return@tracedSync

        val message = when (webhook.category) {
            MailCategory.announcement -> l10n.mail.newAnnouncementReceived
            MailCategory.system -> l10n.mail.newSystemMailReceived
            MailCategory.direct -> l10n.mail.newMailReceived(webhook.senderName)
        }

        webhook.playerUUIDs
            .mapNotNull { server.getPlayer(it) }
            .filter { it.hasPermission(MailPermissions.USE.node) }
            .forEach { it.sendMessage(message) }
    }
}
