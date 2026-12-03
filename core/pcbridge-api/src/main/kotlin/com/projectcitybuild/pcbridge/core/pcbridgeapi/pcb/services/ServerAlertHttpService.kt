package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit

class ServerAlertHttpService(
    private val retrofit: Retrofit,
) {
    suspend fun createAlert(eventPayload: String) = withContext(Dispatchers.IO) {
        retrofit.pcb().createServerAlert(eventPayload.toRequestBody(JSON_MEDIA_TYPE))
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
