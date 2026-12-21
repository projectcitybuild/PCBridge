package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.google.gson.annotations.SerializedName

internal data class OnlinePlayersRequest(
    @SerializedName("uuids")
    val uuids: List<String>,
)
