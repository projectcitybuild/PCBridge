package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.google.gson.annotations.SerializedName
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Block and friend data for a connecting player.
 */
@Serializable
data class SocialData(
    /**
     * Hyphenated UUIDs of every player in a block relationship with
     * this player, in either direction.
     */
    @SerializedName("blocked_uuids")
    val blockedUuids: List<String> = emptyList(),
    @SerializedName("incoming_friend_requests")
    val incomingFriendRequests: Int = 0,
)

/**
 * Another PCB account in a block or friend relationship.
 *
 * @property name Alias of the account's most recently connected Minecraft player
 * @property uuids Every Minecraft player linked to the account
 */
data class SocialAccount(
    val name: String,
    val uuids: List<UUID>,
)

data class FriendRequests(
    val incoming: List<SocialAccount>,
    val outgoing: List<SocialAccount>,
)

enum class FriendRequestOutcome {
    /** A new friend request was sent */
    SENT,

    /** The other player had already sent a request, so they're now friends */
    ACCEPTED,
}
