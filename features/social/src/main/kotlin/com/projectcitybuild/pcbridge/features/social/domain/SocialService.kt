package com.projectcitybuild.pcbridge.features.social.domain

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.checkNotNullLocalized
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequestOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequests
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.SocialAccount
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.SocialHttpService
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID

/**
 * Blocks and friends for players in-game. Players are referred to by name in
 * commands, so this resolves names to UUIDs before calling the PCB API.
 */
class SocialService(
    private val server: Server,
    private val httpService: SocialHttpService,
    private val playerLookup: PlayerLookup,
    private val playerBlocks: PlayerBlocks,
) {
    suspend fun block(
        player: Player,
        targetName: String,
    ): SocialAccount {
        val targetUuid = resolve(targetName)
        val blocked = api { httpService.block(player.uniqueId, targetUuid) }

        // The API tells every server to re-sync both players, but hide them from each
        // other on this server straight away
        playerBlocks.applyBlockLocally(player.uniqueId, blocked.uuids + targetUuid)

        return blocked
    }

    suspend fun unblock(
        player: Player,
        targetName: String,
    ) {
        val targetUuid = resolve(targetName)
        // Not applied locally because the other player may also have blocked this one.
        // The API re-syncs both players, which updates their block lists.
        api { httpService.unblock(player.uniqueId, targetUuid) }
    }

    suspend fun blocks(player: Player): List<SocialAccount> = api { httpService.blocks(player.uniqueId) }

    suspend fun friends(player: Player): List<SocialAccount> = api { httpService.friends(player.uniqueId) }

    suspend fun friendRequests(player: Player): FriendRequests = api { httpService.friendRequests(player.uniqueId) }

    suspend fun sendFriendRequest(
        player: Player,
        targetName: String,
    ): FriendRequestOutcome {
        val targetUuid = resolve(targetName)
        val outcome = api { httpService.sendFriendRequest(player.uniqueId, targetUuid) }

        onlinePlayer(targetUuid)?.sendMessage(
            when (outcome) {
                FriendRequestOutcome.SENT -> l10n.social.friendRequestReceived(player.name)
                FriendRequestOutcome.ACCEPTED -> l10n.social.friendAdded(player.name)
            },
        )
        return outcome
    }

    suspend fun acceptFriendRequest(
        player: Player,
        senderName: String,
    ) {
        val senderUuid = resolve(senderName)
        api { httpService.acceptFriendRequest(player.uniqueId, senderUuid) }

        onlinePlayer(senderUuid)?.sendMessage(l10n.social.friendAdded(player.name))
    }

    suspend fun declineFriendRequest(
        player: Player,
        senderName: String,
    ) {
        val senderUuid = resolve(senderName)
        api { httpService.declineFriendRequest(player.uniqueId, senderUuid) }
    }

    suspend fun removeFriend(
        player: Player,
        friendName: String,
    ) {
        val friendUuid = resolve(friendName)
        api { httpService.removeFriend(player.uniqueId, friendUuid) }
    }

    fun isOnline(account: SocialAccount): Boolean = account.uuids.any { onlinePlayer(it) != null }

    private suspend fun resolve(name: String): UUID = checkNotNullLocalized(playerLookup.findUuid(name)) {
        l10n.errors.errorPlayerNotFound(name)
    }

    private fun onlinePlayer(uuid: UUID): Player? = server.getPlayer(uuid)?.takeIf { it.isOnline }

    /**
     * The API's error messages are written for players (e.g. "That player hasn't linked a
     * PCB account"). Not-found and conflict messages are already shown by the command error
     * handler, but forbidden ones aren't, so surface those here.
     */
    private suspend fun <T> api(call: suspend () -> T): T = try {
        call()
    } catch (e: ResponseParserError.Forbidden) {
        throw IllegalStateException(e.message ?: "You can't do that", e)
    }
}
