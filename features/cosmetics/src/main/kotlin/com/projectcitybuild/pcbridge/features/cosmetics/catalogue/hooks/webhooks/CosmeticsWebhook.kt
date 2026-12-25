package com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.webhooks

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent

/**
 * A cosmetic changed in PCB. The event does not contain the cosmetics.
 */
data object SyncCosmetics : WebhookEvent

class CosmeticsWebhookRoute : WebhookRoute {
    override val path = "events/cosmetics/sync"

    override fun parse(body: JsonElement) = SyncCosmetics
}
