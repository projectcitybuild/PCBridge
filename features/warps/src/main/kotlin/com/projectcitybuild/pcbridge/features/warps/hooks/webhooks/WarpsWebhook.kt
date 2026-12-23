package com.projectcitybuild.pcbridge.features.warps.hooks.webhooks

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpNameData
import com.projectcitybuild.pcbridge.features.warps.domain.data.WarpName
import com.projectcitybuild.pcbridge.features.warps.domain.data.toDomain
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.decode

data class SyncWarps(
    val warpNames: List<WarpName>,
) : WebhookEvent

class WarpsWebhookRoute : WebhookRoute {
    override val path = "events/warps/sync"

    override fun parse(body: JsonElement) = SyncWarps(
        warpNames = body.decode<List<MinecraftWarpNameData>>().map { it.toDomain() },
    )
}
