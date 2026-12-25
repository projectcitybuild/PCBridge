package com.projectcitybuild.pcbridge.runtime.serverevents

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerEventType

/**
 * Handles one type of event from PCB. Bind implementations to this interface in
 * the Koin module of the feature.
 *
 * Most events tell only that something changed. Get the current data from PCB,
 * because more than one change can become one event.
 */
interface ServerEventHandler {
    val type: ServerEventType

    /**
     * Runs on the main thread. If this throws an exception, the engine tries
     * again later. An event can also arrive twice, thus this must be safe to
     * repeat.
     */
    suspend fun handle(event: MinecraftServerEventData)
}
