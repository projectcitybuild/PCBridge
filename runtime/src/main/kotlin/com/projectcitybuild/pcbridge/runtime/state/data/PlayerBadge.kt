package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionMilestoneData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionTrophyData

/**
 * An item in the badge list of a player. Trophies and milestones are also badges.
 */
data class PlayerBadge(
    val displayName: String,
    val unicodeIcon: String,
)

fun MinecraftConnectionBadgeData.toDomain() = PlayerBadge(
    displayName = displayName,
    unicodeIcon = unicodeIcon,
)

fun MinecraftConnectionTrophyData.toDomain() = PlayerBadge(
    displayName = l10n.chatBadge.trophyName(eventTitle, placement),
    unicodeIcon = TROPHY_ICON,
)

fun MinecraftConnectionMilestoneData.toDomain() = PlayerBadge(
    displayName = displayName,
    unicodeIcon = unicodeIcon,
)

fun MinecraftConnectionPlayerData.allBadges(): List<PlayerBadge> = badges.map { it.toDomain() } +
    trophies.map { it.toDomain() } +
    milestones.map { it.toDomain() }

// The API has no icon for a trophy.
private const val TROPHY_ICON = "★"
