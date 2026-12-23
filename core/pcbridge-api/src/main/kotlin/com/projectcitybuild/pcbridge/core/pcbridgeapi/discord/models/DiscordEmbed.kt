package com.projectcitybuild.pcbridge.core.pcbridgeapi.discord.models

import kotlinx.serialization.Serializable

@Serializable
data class DiscordEmbed(
    val title: String? = null,
    // Always "rich" for webhook embeds
    val type: String = "rich",
    val description: String? = null,
    val timestamp: String? = null,
    val color: Int? = null,
    val author: DiscordAuthorEmbed? = null,
    val thumbnail: DiscordThumbnailEmbed? = null,
    val fields: List<DiscordFieldEmbed>? = null,
)
