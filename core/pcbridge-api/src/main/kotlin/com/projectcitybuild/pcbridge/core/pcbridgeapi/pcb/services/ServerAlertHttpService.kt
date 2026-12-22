package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreSecurityAlertRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit

class ServerAlertHttpService(
    private val retrofit: Retrofit,
) {
    suspend fun createAlert(alert: StoreSecurityAlertRequest) = withContext(Dispatchers.IO) {
        retrofit.pcb().createServerAlert(alert)
    }
}
