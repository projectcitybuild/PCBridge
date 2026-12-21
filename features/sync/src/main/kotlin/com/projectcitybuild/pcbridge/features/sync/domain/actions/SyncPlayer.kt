package com.projectcitybuild.pcbridge.features.sync.domain.actions

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.platform.paper.extensions.onlinePlayer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import org.bukkit.Server
import java.util.UUID

class SyncPlayer(
    private val session: SessionStore,
    private val time: LocalizedTime,
    private val connectionRepository: ConnectionRepository,
    private val server: Server,
    private val eventBroadcaster: SpigotEventBroadcaster,
) {
    suspend fun execute(playerUUID: UUID) {
        val matchingPlayer = server.onlinePlayer(uuid = playerUUID)
        if (matchingPlayer == null) {
            log.info { "Skipping sync, player ($playerUUID) not found" }
            return
        }

        log.info { "Creating player state for $playerUUID" }

        val playerData = connectionRepository.auth(
            uuid = matchingPlayer.uniqueId,
            ip = matchingPlayer.address?.address,
        )
        val playerSession = PlayerSession.fromPlayerData(
            playerData.player,
            connectedAt = time.now(),
        ).copy(entityId = matchingPlayer.entityId)
        val prevState = session.state.players[playerUUID]
        session.mutate { state ->
            state.copy(players = state.players + mapOf(playerUUID to playerSession))
        }
        eventBroadcaster.broadcast(
            PlayerStateUpdatedEvent(
                prevState = prevState,
                state = playerSession,
                playerUUID = playerUUID,
            ),
        )
        matchingPlayer.sendMessage(l10n.sync.syncAccountSynced)
    }
}
