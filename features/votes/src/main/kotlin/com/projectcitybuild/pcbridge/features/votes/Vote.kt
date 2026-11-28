package com.projectcitybuild.pcbridge.features.votes

data class Vote(
    val serviceName: String,
    val username: String,
    val address: String,
    val timestamp: Long,
    val additionalData: String? = null,
)
