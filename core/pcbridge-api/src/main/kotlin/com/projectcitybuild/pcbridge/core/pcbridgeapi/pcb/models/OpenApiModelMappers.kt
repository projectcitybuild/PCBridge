package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.FriendRequestResultData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.FriendRequestsData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionSocialData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBlockIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerOpElevation
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.SocialAccountData
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.UUID
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.Account as OpenApiAccount
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.FriendRequestOutcome as OpenApiFriendRequestOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer as OpenApiPlayer
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerData as OpenApiPlayerData

fun MinecraftConnectionAuthData.toDomain() = Authorization(
    player = player?.toDomain(),
    bans =
        bans?.let {
            Bans(
                uuid = it.uuid?.toDomain(),
                ip = it.ip?.toDomain(),
            )
        },
)

private fun MinecraftConnectionPlayerData.toDomain() = PlayerData(
    account = account?.toDomain(),
    player = player.toDomain(),
    roles = roles.map(MinecraftConnectionRoleData::toDomain),
    badges = badges.map(MinecraftConnectionBadgeData::toDomain),
    elevation = elevation?.toDomain(),
    social = socialOrNull()?.let {
        SocialData(
            blockedUuids = it.blockedUuids,
            incomingFriendRequests = it.incomingFriendRequests,
        )
    } ?: SocialData(),
)

/**
 * Gson ignores Kotlin nullability, so `social` is null at runtime if the API
 * doesn't send it (e.g. a PCB web version from before blocks and friends existed).
 */
@Suppress("USELESS_CAST")
private fun MinecraftConnectionPlayerData.socialOrNull(): MinecraftConnectionSocialData? = social as MinecraftConnectionSocialData?

fun SocialAccountData.toDomain() = SocialAccount(
    name = name,
    uuids = uuids.map(UUID::fromString),
)

fun MinecraftPlayerBlockIndex200Response.toDomain() = data.map(SocialAccountData::toDomain)

fun FriendRequestsData.toDomain() = FriendRequests(
    incoming = incoming.map(SocialAccountData::toDomain),
    outgoing = outgoing.map(SocialAccountData::toDomain),
)

fun FriendRequestResultData.toDomain() = when (outcome) {
    OpenApiFriendRequestOutcome.sent -> FriendRequestOutcome.SENT
    OpenApiFriendRequestOutcome.accepted -> FriendRequestOutcome.ACCEPTED
}

private fun OpenApiAccount.toDomain() = Account(
    id = id.toString(),
    username = checkNotNull(username) { "PCB connection response included an account without a username." },
)

private fun OpenApiPlayer.toDomain() = Player(
    id = id,
    uuid = uuid,
    alias = alias,
    connectionFlagged = connectionFlagged ?: false,
    lastSeenAt = lastSeenAt?.toLocalDateTime(),
)

private fun OpenApiPlayerData.toDomain() = Player(
    id = id,
    uuid = uuid,
    alias = alias,
    connectionFlagged = connectionFlagged ?: false,
    lastSeenAt = lastSeenAt?.toLocalDateTime(),
)

private fun MinecraftConnectionRoleData.toDomain() = Role(
    id = id,
    name = name,
    minecraftName = minecraftName,
    hoverText = minecraftHoverText,
    displayName = minecraftDisplayName,
    roleType = roleType,
    displayPriority = displayPriority,
)

private fun MinecraftConnectionBadgeData.toDomain() = Badge(
    displayName = displayName,
    unicodeIcon = unicodeIcon,
)

fun PlayerOpElevation.toDomain() = HttpOpElevation(
    id = id.toLong(),
    playerId = playerId.toLong(),
    reason = reason,
    startedAt = Instant.parse(startedAt),
    endedAt = Instant.parse(endedAt),
)

fun MinecraftPlayerBanData.toDomain() = PlayerBan(
    id = id,
    bannedPlayerAlias = bannedAliasAtTime,
    reason = reason,
    createdAt = checkNotNull(createdAt) { "PCB ban response omitted created_at." }.toLocalDateTime(),
    updatedAt = checkNotNull(updatedAt) { "PCB ban response omitted updated_at." }.toLocalDateTime(),
    expiresAt = expiresAt?.toLocalDateTime(),
    unbannedAt = unbannedAt?.toLocalDateTime(),
    unbannerPlayerId = unbannerPlayerId?.toString(),
    unbanType = unbanType,
)

fun GameIPBan.toDomain() = IPBan(
    id = id,
    ipAddress = ipAddress,
    bannerPlayerId = bannerPlayerId,
    reason = reason,
    createdAt = checkNotNull(createdAt) { "PCB IP ban response omitted created_at." }.toLocalDateTime(),
    updatedAt = checkNotNull(updatedAt) { "PCB IP ban response omitted updated_at." }.toLocalDateTime(),
    unbannedAt = unbannedAt?.toLocalDateTime(),
    unbannerPlayerId = unbannerPlayerId?.toString(),
    unbanType = unbanType,
)

fun MinecraftBuildData.toDomain() = Build(
    id = id,
    name = name,
    description = description,
    lore = lore,
    votes = votes,
    world = world,
    x = x.toDouble(),
    y = y.toDouble(),
    z = z.toDouble(),
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
    createdAt = checkNotNull(createdAt) { "PCB build response omitted created_at." }.toLocalDateTime(),
    updatedAt = checkNotNull(updatedAt) { "PCB build response omitted updated_at." }.toLocalDateTime(),
    player = player?.toDomain(),
)

fun MinecraftHomeData.toDomain() = Home(
    id = id,
    name = name,
    world = world,
    x = x.toDouble(),
    y = y.toDouble(),
    z = z.toDouble(),
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
    createdAt = checkNotNull(createdAt) { "PCB home response omitted created_at." }.toLocalDateTime(),
    updatedAt = checkNotNull(updatedAt) { "PCB home response omitted updated_at." }.toLocalDateTime(),
)

fun MinecraftWarpData.toDomain() = Warp(
    id = id,
    name = name,
    world = world,
    x = x.toDouble(),
    y = y.toDouble(),
    z = z.toDouble(),
    pitch = pitch.toFloat(),
    yaw = yaw.toFloat(),
)

fun MinecraftBuildIndex200Response.toDomain() = PaginatedList(
    data = data.map(MinecraftBuildData::toDomain),
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)

fun MinecraftPlayerHomeIndex200Response.toDomain() = PaginatedList(
    data = data.map(MinecraftHomeData::toDomain),
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)

fun MinecraftWarpIndex200Response.toDomain() = PaginatedList(
    data = data.map(MinecraftWarpData::toDomain),
    currentPage = currentPage,
    perPage = perPage,
    to = to,
    total = total,
)

private fun String.toLocalDateTime(): LocalDateTime = OffsetDateTime.parse(this).toLocalDateTime()
