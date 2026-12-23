package com.projectcitybuild.pcbridge.features.sync.hooks.webhooks

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.support.java.uuidFromUnsanitizedString
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.decode
import java.util.UUID

data class PlayerSyncRequested(
    val playerUUID: UUID,
) : WebhookEvent

class PlayerSyncWebhookRoute : WebhookRoute {
    override val path = "events/player/sync"

    override fun parse(body: JsonElement) = PlayerSyncRequested(
        playerUUID = uuidFromUnsanitizedString(requireNotNull(body.decode<Request>().uuid) { "uuid is missing" }),
    )

    private data class Request(
        val uuid: String?,
    )
}
