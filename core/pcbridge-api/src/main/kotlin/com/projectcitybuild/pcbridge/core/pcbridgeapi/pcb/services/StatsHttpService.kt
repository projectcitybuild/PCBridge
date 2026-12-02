package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit

class StatsHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun incrementStatsEvent(eventPayload: String) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().incrementStats(eventPayload.toRequestBody(JSON_MEDIA_TYPE))
        }
    }

    suspend fun recordPlayerKillEvent(eventPayload: String) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().recordPlayerKill(eventPayload.toRequestBody(JSON_MEDIA_TYPE))
        }
    }

    suspend fun incrementWorldTimesEvent(eventPayload: String) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().incrementWorldTimes(eventPayload.toRequestBody(JSON_MEDIA_TYPE))
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
