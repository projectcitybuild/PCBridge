package com.projectcitybuild.pcbridge.features.bans.hooks.webhooks

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.decode

data class IPBanRequested(
    val ban: GameIPBan,
) : WebhookEvent

class IpBanWebhookRoute : WebhookRoute {
    override val path = "events/ban/ip"

    override fun parse(body: JsonElement) = IPBanRequested(ban = body.decode<GameIPBan>())
}
