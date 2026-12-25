package com.projectcitybuild.pcbridge.core.testsupport

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.Account
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionMilestoneData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionSocialData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionTrophyData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MoveMode
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerOpElevation
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.TeleportMode
import java.util.UUID

// The generated OpenAPI models have no defaults for required fields. These
// functions let a test set only the fields that it uses.

fun apiAccount(
    id: Int = 1,
    username: String? = "account",
) = Account(
    id = id,
    lastLoginAt = null,
    createdAt = null,
    updatedAt = null,
    username = username,
    activated = true,
    isTotpEnabled = false,
    termsAccepted = true,
)

fun apiPlayer(
    id: Int = 1,
    uuid: String = UUID.randomUUID().toString(),
    alias: String? = null,
    connectionFlagged: Boolean = false,
    lastSeenAt: String? = null,
    teleportMode: TeleportMode = TeleportMode.request,
) = MinecraftPlayer(
    id = id,
    uuid = uuid,
    alias = alias,
    nickname = null,
    muted = 0,
    walkSpeed = 1.0,
    flySpeed = 1.0,
    blocksTravelled = 0,
    blocksDestroyed = 0,
    blocksPlaced = 0,
    playTime = 0,
    afkTime = 0,
    sessions = 0,
    accountId = null,
    lastSeenAt = lastSeenAt,
    lastConnectedAt = null,
    createdAt = null,
    updatedAt = null,
    teleportMode = teleportMode,
    moveMode = MoveMode.entries.first(),
    lastLocationWorldUuid = null,
    lastLocationX = null,
    lastLocationY = null,
    lastLocationZ = null,
    lastLocationPitch = null,
    lastLocationYaw = null,
    deaths = 0,
    mobKills = 0,
    playerKills = 0,
    connectionFlagged = connectionFlagged,
)

fun apiRole(
    name: String,
    id: Int = name.hashCode(),
    minecraftName: String? = null,
    minecraftHoverText: String? = null,
    minecraftDisplayName: String? = null,
    roleType: String? = null,
    displayPriority: Int? = null,
) = MinecraftConnectionRoleData(
    id = id,
    name = name,
    minecraftName = minecraftName,
    minecraftHoverText = minecraftHoverText,
    minecraftDisplayName = minecraftDisplayName,
    roleType = roleType,
    displayPriority = displayPriority,
)

fun apiPlayerData(
    roles: List<MinecraftConnectionRoleData> = emptyList(),
    badges: List<MinecraftConnectionBadgeData> = emptyList(),
    trophies: List<MinecraftConnectionTrophyData> = emptyList(),
    milestones: List<MinecraftConnectionMilestoneData> = emptyList(),
    account: Account? = null,
    player: MinecraftPlayer = apiPlayer(),
    elevation: PlayerOpElevation? = null,
) = MinecraftConnectionPlayerData(
    roles = roles,
    badges = badges,
    trophies = trophies,
    milestones = milestones,
    account = account,
    player = player,
    elevation = elevation,
    permissionGroups = emptyList(),
    permissionNodes = emptyList(),
    social = MinecraftConnectionSocialData(
        blockedUuids = emptyList(),
        incomingFriendRequests = 0,
    ),
)

fun apiPlayerBan(
    id: Int = 1,
    reason: String? = null,
    expiresAt: String? = null,
    unbannedAt: String? = null,
) = MinecraftPlayerBanData(
    id = id,
    bannedPlayerId = 1,
    bannedAliasAtTime = "alias",
    bannerPlayerId = null,
    reason = reason,
    additionalInfo = null,
    expiresAt = expiresAt,
    createdAt = "2024-01-01T00:00:00.000000Z",
    updatedAt = "2024-01-01T00:00:00.000000Z",
    unbannedAt = unbannedAt,
    unbannerPlayerId = null,
    unbanType = null,
)

fun apiIpBan(
    id: Int = 1,
    ipAddress: String = "192.168.0.1",
    reason: String = "reason",
    unbannedAt: String? = null,
) = GameIPBan(
    id = id,
    bannerPlayerId = 10,
    ipAddress = ipAddress,
    reason = reason,
    createdAt = "2024-01-01T00:00:00.000000Z",
    updatedAt = "2024-01-01T00:00:00.000000Z",
    unbannedAt = unbannedAt,
    unbannerPlayerId = null,
    unbanType = null,
)

fun apiBuild(
    id: Int = 1,
    name: String,
    description: String? = null,
    lore: String? = null,
    votes: Int = 0,
    world: String = "world",
    x: Double = 0.0,
    y: Double = 0.0,
    z: Double = 0.0,
    pitch: String = "0.0",
    yaw: String = "0.0",
    player: MinecraftPlayerData? = null,
) = MinecraftBuildData(
    id = id,
    playerId = 1,
    name = name,
    description = description,
    lore = lore,
    votes = votes,
    world = world,
    x = x,
    y = y,
    z = z,
    pitch = pitch,
    yaw = yaw,
    createdAt = null,
    updatedAt = null,
    player = player,
)

fun apiBuildOwner(alias: String) = MinecraftPlayerData(
    id = 1,
    uuid = UUID.randomUUID().toString(),
    alias = alias,
    nickname = null,
    muted = 0,
    connectionFlagged = false,
    walkSpeed = 1.0,
    flySpeed = 1.0,
    teleportMode = null,
    moveMode = null,
    lastLocationWorldUuid = null,
    lastLocationX = null,
    lastLocationY = null,
    lastLocationZ = null,
    lastLocationPitch = null,
    lastLocationYaw = null,
    sessions = 0,
    playTime = 0,
    afkTime = 0,
    blocksPlaced = 0,
    blocksDestroyed = 0,
    blocksTravelled = 0,
    deaths = 0,
    mobKills = 0,
    playerKills = 0,
    accountId = null,
    lastSeenAt = null,
    lastConnectedAt = null,
    createdAt = null,
    updatedAt = null,
)

fun apiHome(
    id: Int = 1,
    name: String,
    worldUuid: String = "00000000-0000-0000-0000-000000000001",
    worldName: String = "world",
    x: Double = 10.0,
    y: Double = 70.0,
    z: Double = -5.0,
    pitch: String = "15.0",
    yaw: String = "45.0",
) = MinecraftHomeData(
    id = id,
    playerId = 1,
    name = name,
    worldUuid = worldUuid,
    worldName = worldName,
    x = x,
    y = y,
    z = z,
    pitch = pitch,
    yaw = yaw,
    createdAt = null,
    updatedAt = null,
)

fun apiWarp(
    id: Int = 1,
    name: String,
    worldUuid: String = "00000000-0000-0000-0000-000000000001",
    worldName: String = "world",
    x: Double = 10.0,
    y: Double = 70.0,
    z: Double = -5.0,
    pitch: String = "15.0",
    yaw: String = "45.0",
) = MinecraftWarpData(
    id = id,
    name = name,
    worldUuid = worldUuid,
    worldName = worldName,
    x = x,
    y = y,
    z = z,
    pitch = pitch,
    yaw = yaw,
    createdAt = null,
    updatedAt = null,
)
