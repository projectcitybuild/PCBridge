package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequestOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequests
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.SocialAccount
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toDomain
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

/**
 * Blocks and friendships between PCB accounts.
 *
 * Failures (e.g. the target has no PCB account) are thrown as
 * [com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError]
 * with a player-facing message from the API.
 */
class SocialHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun blocks(playerUUID: UUID): List<SocialAccount> = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getBlocks(playerUUID.toString())
        }.toDomain()
    }

    suspend fun block(
        playerUUID: UUID,
        targetUUID: UUID,
    ): SocialAccount = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().createBlock(playerUUID.toString(), targetUUID.toString())
        }.toDomain()
    }

    suspend fun unblock(
        playerUUID: UUID,
        targetUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().deleteBlock(playerUUID.toString(), targetUUID.toString())
        }
    }

    suspend fun friends(playerUUID: UUID): List<SocialAccount> = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getFriends(playerUUID.toString())
        }.toDomain()
    }

    suspend fun removeFriend(
        playerUUID: UUID,
        targetUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().deleteFriend(playerUUID.toString(), targetUUID.toString())
        }
    }

    suspend fun friendRequests(playerUUID: UUID): FriendRequests = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getFriendRequests(playerUUID.toString())
        }.toDomain()
    }

    suspend fun sendFriendRequest(
        playerUUID: UUID,
        targetUUID: UUID,
    ): FriendRequestOutcome = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().createFriendRequest(playerUUID.toString(), targetUUID.toString())
        }.toDomain()
    }

    suspend fun acceptFriendRequest(
        playerUUID: UUID,
        senderUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().acceptFriendRequest(playerUUID.toString(), senderUUID.toString())
        }
    }

    suspend fun declineFriendRequest(
        playerUUID: UUID,
        senderUUID: UUID,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().declineFriendRequest(playerUUID.toString(), senderUUID.toString())
        }
    }
}
