package com.projectcitybuild.pcbridge.features.bans.hooks.webhooks

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.decode

data class UUIDBanRequested(
    val ban: MinecraftPlayerBanData,
    val bannedPlayer: MinecraftPlayer?,
) : WebhookEvent

class UuidBanWebhookRoute : WebhookRoute {
    override val path = "events/ban/uuid"

    /**
     * PCB adds the banned player to the ban. The ban schema of the specification
     * does not have this field, thus read it separately.
     */
    override fun parse(body: JsonElement) = UUIDBanRequested(
        ban = body.decode<MinecraftPlayerBanData>(),
        bannedPlayer = body.asJsonObject
            .get("banned_player")
            ?.takeUnless { it.isJsonNull }
            ?.decode<MinecraftPlayer>(),
    )
}
