package com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.events

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogueLoader
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler

class CosmeticsChangedHandler(
    private val loader: CosmeticCatalogueLoader,
) : ServerEventHandler {
    override val type = ServerEventType.cosmetics_changed

    override suspend fun handle(event: MinecraftServerEventData) = loader.refresh()
}
