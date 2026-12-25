package com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.listeners

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogueLoader
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.webhooks.SyncCosmetics
import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.webhooks.events.WebhookReceivedEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class CosmeticsWebhookListener(
    private val loader: CosmeticCatalogueLoader,
) : Listener {
    @EventHandler
    suspend fun onCosmeticsUpdated(event: WebhookReceivedEvent) = event.traced(cosmeticsTracer, this::class.java) {
        if (event.webhook !is SyncCosmetics) return@traced

        loader.refresh()
    }
}
