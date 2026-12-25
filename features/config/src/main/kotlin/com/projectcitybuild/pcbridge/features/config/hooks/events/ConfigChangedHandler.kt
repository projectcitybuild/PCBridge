package com.projectcitybuild.pcbridge.features.config.hooks.events

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler

class ConfigChangedHandler(
    private val remoteConfig: RemoteConfig,
) : ServerEventHandler {
    override val type = ServerEventType.config_changed

    override suspend fun handle(event: MinecraftServerEventData) = remoteConfig.refresh()
}
