package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData

data class PlayerBadge(
    val displayName: String,
    val unicodeIcon: String,
)

fun MinecraftConnectionBadgeData.toDomain() = PlayerBadge(
    displayName = displayName,
    unicodeIcon = unicodeIcon,
)
