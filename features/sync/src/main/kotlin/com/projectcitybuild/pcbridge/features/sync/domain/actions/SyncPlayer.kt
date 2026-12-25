package com.projectcitybuild.pcbridge.features.sync.domain.actions

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.platform.paper.extensions.onlinePlayer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.latestLoadout
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID

/**
 * Gets the current data of an online player from PCB.
 */
class SyncPlayer(
    private val session: SessionStore,
    private val time: LocalizedTime,
    private val connectionRepository: ConnectionRepository,
    private val server: Server,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val refreshActions: () -> List<PlayerDataRefreshAction>,
) {
    suspend fun execute(playerUUID: UUID) {
        val player = server.onlinePlayer(uuid = playerUUID)
        if (player == null) {
            log.debug { "Skipping sync, player ($playerUUID) not found" }
            return
        }

        val latest = connectionRepository.state(
            uuid = player.uniqueId,
            ip = player.address?.address,
        )
        // If not, a player who left during the request gets a session again.
        if (!player.isOnline) return

        // PCB does not send the data of a banned player
        latest.player?.let { updateSession(player, it) }
        refreshActions().forEach { action ->
            if (player.isOnline) action.onRefreshed(player, latest)
        }
    }

    private suspend fun updateSession(
        player: Player,
        latest: MinecraftConnectionPlayerData,
    ) {
        var prevState: PlayerSession? = null
        var nextState: PlayerSession? = null
        session.mutate { state ->
            val prev = state.players[player.uniqueId]
            val next = nextSession(prev, latest, player)
            prevState = prev
            nextState = next
            state.copy(players = state.players + (player.uniqueId to next))
        }
        eventBroadcaster.broadcast(
            PlayerStateUpdatedEvent(
                prevState = prevState,
                state = checkNotNull(nextState),
                playerUUID = player.uniqueId,
            ),
        )
        log.info { "Synced the data of ${player.uniqueId}" }
        player.sendMessage(l10n.sync.syncAccountSynced)
    }

    /**
     * A sync gets new player data, but it does not start a new session.
     */
    private fun nextSession(
        prev: PlayerSession?,
        latest: MinecraftConnectionPlayerData,
        player: Player,
    ): PlayerSession {
        val next = PlayerSession.fromPlayerData(
            latest,
            connectedAt = prev?.connectedAt ?: time.now(),
        ).copy(
            afkStartedAt = prev?.afkStartedAt,
            entityId = player.entityId,
        )
        val synced = next.syncedValue ?: return next
        return next.copy(
            synced = synced.copy(loadout = latestLoadout(prev?.syncedValue?.loadout, synced.loadout)),
        )
    }
}
