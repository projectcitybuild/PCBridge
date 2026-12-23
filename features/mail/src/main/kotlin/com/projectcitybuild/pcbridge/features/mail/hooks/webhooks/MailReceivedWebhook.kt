package com.projectcitybuild.pcbridge.features.mail.hooks.webhooks

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.support.java.uuidFromUnsanitizedString
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.decode
import java.util.UUID

data class PlayerMailReceived(
    val playerUUIDs: List<UUID>,
    val category: MailCategory,
    val senderName: String,
) : WebhookEvent {
    // Webhooks are logged. Log the count, not every UUID of a large announcement.
    override fun toString() = "PlayerMailReceived(players=${playerUUIDs.size}, category=$category, senderName=$senderName)"
}

/**
 * PCB tells the server that players received mail, so that online players can be told
 */
class MailReceivedWebhookRoute : WebhookRoute {
    override val path = "events/mail/received"

    override fun parse(body: JsonElement): PlayerMailReceived {
        val request = body.decode<Request>()
        require(!request.playerUuids.isNullOrEmpty()) { "player_uuids is missing" }

        return PlayerMailReceived(
            playerUUIDs = request.playerUuids.map(::uuidFromUnsanitizedString),
            category = requireNotNull(MailCategory.decode(request.category)) { "category is missing or unknown" },
            senderName = requireNotNull(request.sender) { "sender is missing" },
        )
    }

    private data class Request(
        @SerializedName("player_uuids")
        val playerUuids: List<String>?,
        val category: String?,
        val sender: String?,
    )
}
