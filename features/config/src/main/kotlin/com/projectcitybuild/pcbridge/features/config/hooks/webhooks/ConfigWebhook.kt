package com.projectcitybuild.pcbridge.features.config.hooks.webhooks

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConfigApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toRemoteConfigVersion
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.decode

data class SyncRemoteConfig(
    val config: RemoteConfigVersion,
) : WebhookEvent

class ConfigWebhookRoute : WebhookRoute {
    override val path = "events/config"

    override fun parse(body: JsonElement) = SyncRemoteConfig(
        config = body.decode<MinecraftConfigApiData>().toRemoteConfigVersion(),
    )
}
