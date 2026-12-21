package com.projectcitybuild.pcbridge.platform.webserver.data.requests

import com.google.gson.annotations.SerializedName

/**
 * Fields are nullable, because Gson does not check that required fields are present
 */
internal data class MailReceivedRequest(
    @SerializedName("player_uuids")
    val playerUuids: List<String>?,
    @SerializedName("category")
    val category: String?,
    @SerializedName("sender")
    val sender: String?,
)
