package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit

class StatsHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun incrementStats(event: StoreMinecraftStatsRequest) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().incrementStats(event)
        }
    }

    suspend fun recordPlayerKill(event: MinecraftPlayerKillStoreRequest) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().recordPlayerKill(event)
        }
    }

    suspend fun incrementWorldTimes(event: StoreMinecraftPlayerWorldTimesRequest) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().incrementWorldTimes(event)
        }
    }
}
