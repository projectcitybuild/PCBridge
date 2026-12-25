package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftServerEventRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit

class ServerEventHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    /**
     * Gets the events that wait for this server, oldest first.
     *
     * PCB sends an event again in each response until this server acknowledges
     * it. The type of an event is null if this version does not know the type.
     *
     * @param acknowledgedIds The events that PCB can delete.
     */
    suspend fun poll(acknowledgedIds: List<Int>): List<MinecraftServerEventData> = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().pollEvents(ServerMinecraftServerEventRequest(acknowledgedIds = acknowledgedIds))
        }.events
    }
}
