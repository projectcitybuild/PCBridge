package com.projectcitybuild.pcbridge.features.mail.hooks.events

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.core.support.java.uuidFromUnsanitizedString
import com.projectcitybuild.pcbridge.features.mail.MailPermissions
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import org.bukkit.Server

/**
 * Tells online players when PCB says that they received mail. Players who are
 * offline are told when they next join.
 */
class MailReceivedHandler(
    private val server: Server,
) : ServerEventHandler {
    override val type = ServerEventType.mail_received

    override suspend fun handle(event: MinecraftServerEventData) {
        val mail = requireNotNull(event.mail) { "The event has no mail" }
        val message = when (mail.category) {
            MailCategory.announcement -> l10n.mail.newAnnouncementReceived
            MailCategory.system -> l10n.mail.newSystemMailReceived
            MailCategory.direct -> l10n.mail.newMailReceived(mail.sender)
        }

        mail.playerUuids
            .mapNotNull { server.getPlayer(uuidFromUnsanitizedString(it)) }
            .filter { it.hasPermission(MailPermissions.USE.node) }
            .forEach { it.sendMessage(message) }
    }
}
