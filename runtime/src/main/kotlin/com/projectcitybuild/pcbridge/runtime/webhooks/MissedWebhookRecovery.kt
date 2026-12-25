package com.projectcitybuild.pcbridge.runtime.webhooks

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartStage
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.latestLoadout
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.bukkit.Server
import org.bukkit.entity.Player
import kotlin.coroutines.CoroutineContext

/**
 * Gets the data that PCB possibly sent in a webhook during a hot reload.
 *
 * The web server does not run during the swap, and PCB does not tell the server
 * which webhooks failed. Thus this service gets the remote configuration and the
 * data of the online players again. It does this in the background.
 */
class MissedWebhookRecovery(
    private val server: Server,
    private val session: SessionStore,
    private val connectionRepository: ConnectionRepository,
    private val remoteConfig: RemoteConfig,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val refreshActions: () -> List<PlayerDataRefreshAction>,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BackgroundService {
    // Start last. A webhook that PCB sends after this gets to the web server.
    override val stage = StartStage.AFTER_HTTP_SERVER
    override val priority = 1_000

    private var job: Job? = null

    override suspend fun start(reason: StartReason) {
        if (reason != StartReason.ENGINE_SWAP) return
        job = CoroutineScope(dispatcher).launch { recover() }
    }

    override suspend fun stop(reason: ShutdownReason) {
        job?.cancelAndJoin()
        job = null
    }

    private suspend fun recover() {
        runSafely("the remote configuration") { remoteConfig.refresh() }

        val players = withContext(minecraftDispatcher()) { server.onlinePlayers.toList() }
        val permits = Semaphore(MAX_SIMULTANEOUS_REQUESTS)
        coroutineScope {
            players.forEach { player ->
                launch {
                    permits.withPermit {
                        runSafely("the data of player ${player.uniqueId}") { refresh(player) }
                    }
                }
            }
        }
    }

    private suspend fun refresh(player: Player) {
        val uuid = player.uniqueId
        // A player without a session is authorized again, which gets new data.
        val before = session.state.players[uuid] ?: return
        val authorization = connectionRepository.auth(uuid = uuid, ip = player.address?.address)

        updateSession(player, before, authorization)
        withContext(minecraftDispatcher()) {
            refreshActions().forEach { action ->
                if (player.isOnline) action.onRefreshed(player, authorization)
            }
        }
    }

    private suspend fun updateSession(
        player: Player,
        before: PlayerSession,
        authorization: MinecraftConnectionAuthData,
    ) {
        val current = before.syncedValue
        val received = PlayerSession.fromPlayerData(authorization.player, before.connectedAt).syncedValue ?: return
        val next = received.copy(
            // This value is different after each connection of the player.
            player = received.player?.copy(lastSeenAt = current?.player?.lastSeenAt),
            // This server controls the OP elevation. Its data can be newer.
            opElevation = current?.opElevation,
            loadout = latestLoadout(current?.loadout, received.loadout),
        )
        if (next == current) return

        var change: Pair<PlayerSession, PlayerSession>? = null
        session.mutate { state ->
            change = null
            val latest = state.players[player.uniqueId]
            // If the session changed during the request, its data is newer.
            if (latest == null || latest.synced != before.synced) return@mutate state
            val updated = latest.copy(synced = next)
            change = latest to updated
            state.copy(players = state.players + (player.uniqueId to updated))
        }
        val (previous, updated) = change ?: return
        log.info { "The data of ${player.uniqueId} changed during the hot reload" }
        eventBroadcaster.broadcast(
            PlayerStateUpdatedEvent(
                prevState = previous,
                state = updated,
                playerUUID = player.uniqueId,
            ),
        )
    }

    private suspend fun runSafely(
        subject: String,
        work: suspend () -> Unit,
    ) {
        try {
            work()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            // Do not report to the error tracker: an outage of PCB makes an
            // error for each player.
            log.warn { "Could not get $subject again after the hot reload: ${failure.message}" }
        }
    }

    private companion object {
        /**
         * Keeps connections to PCB free for the work of the players.
         */
        const val MAX_SIMULTANEOUS_REQUESTS = 3
    }
}
