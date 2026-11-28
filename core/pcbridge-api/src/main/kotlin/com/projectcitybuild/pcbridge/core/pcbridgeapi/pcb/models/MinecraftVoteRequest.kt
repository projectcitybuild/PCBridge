package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

data class MinecraftVoteRequest(
    val eventId: String,
    val playerUuid: String,
    val username: String,
    val serviceName: String,
    val address: String,
    val timestamp: Long,
    val additionalData: String? = null,
)
